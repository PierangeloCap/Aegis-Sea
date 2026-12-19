import { DatePipe, DecimalPipe } from '@angular/common';
import {
  AfterViewInit,
  Component,
  ElementRef,
  OnDestroy,
  OnInit,
  ViewChild,
  effect,
  inject,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import * as L from 'leaflet';
import {
  Asset,
  AuditOutcome,
  AuditPageResponse,
  Mission,
  MissionStatus,
  RestrictedZone,
  Vessel,
} from '../../core/models/aegis.models';
import { AuthService } from '../../core/services/auth.service';
import { OpsApiService } from '../../core/services/ops-api.service';
import { VesselStreamService } from '../../core/services/vessel-stream.service';

type ActiveTab = 'map' | 'missions' | 'audit';

interface MissionOverlay {
  routeLine: L.Polyline;
  targetRing: L.CircleMarker;
  assetMarker: L.CircleMarker;
  progress: number; // 0 = in base (AUTHORIZED), 0..1 = in volo/navigazione (IN_PROGRESS), 1 = ON TARGET
}

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [FormsModule, DatePipe, DecimalPipe],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.scss',
})
export class DashboardComponent implements OnInit, AfterViewInit, OnDestroy {
  readonly auth = inject(AuthService);
  readonly stream = inject(VesselStreamService);
  private readonly api = inject(OpsApiService);

  @ViewChild('mapContainer') private mapContainer?: ElementRef<HTMLDivElement>;

  private map: L.Map | null = null;
  private readonly vesselMarkers = new Map<string, L.CircleMarker>();
  private readonly missionOverlays = new Map<number, MissionOverlay>();
  private readonly zoneLayers: L.Polygon[] = [];
  private healthTimer: ReturnType<typeof setInterval> | null = null;
  private interceptTimer: ReturnType<typeof setInterval> | null = null;

  readonly activeTab = signal<ActiveTab>('map');
  readonly gatewayHealth = signal<'UP' | 'DOWN' | 'CHECKING'>('CHECKING');
  readonly zones = signal<RestrictedZone[]>([]);
  readonly missions = signal<Mission[]>([]);
  readonly assets = signal<Asset[]>([]);
  readonly auditPage = signal<AuditPageResponse | null>(null);
  readonly selectedVessel = signal<Vessel | null>(null);
  readonly toast = signal<{ text: string; type: 'ok' | 'err' } | null>(null);

  selectedAssetId: number | null = null;
  interceptNotes = '';
  auditActionFilter = '';
  auditOutcomeFilter: AuditOutcome | '' = '';
  readonly auditPageIndex = signal(0);

  constructor() {
    effect(() => {
      const list = this.stream.vessels();
      const activeMissions = this.missions();
      this.syncVesselMarkers(list);
      this.syncMissionOverlays(activeMissions, list);

      const current = this.selectedVessel();
      if (current) {
        const refreshed = list.find((v) => v.mmsi === current.mmsi);
        if (refreshed) {
          this.selectedVessel.set(refreshed);
        }
      }
    });
  }

  ngOnInit(): void {
    this.pollHealth();
    this.healthTimer = setInterval(() => this.pollHealth(), 15000);
    this.interceptTimer = setInterval(() => this.advanceInterceptors(), 250);

    this.api.getVessels().subscribe({
      next: (list) => this.stream.setInitialVessels(list),
    });
    this.api.getZones().subscribe({
      next: (list) => {
        this.zones.set(list);
        this.renderZones(list);
      },
    });

    this.loadMissionsAndAssets();
    this.stream.connect();
  }

  ngAfterViewInit(): void {
    this.initMap();
    this.renderZones(this.zones());
    this.syncVesselMarkers(this.stream.vessels());
    this.syncMissionOverlays(this.missions(), this.stream.vessels());
  }

  ngOnDestroy(): void {
    if (this.healthTimer) {
      clearInterval(this.healthTimer);
    }
    if (this.interceptTimer) {
      clearInterval(this.interceptTimer);
    }
    this.stream.disconnect();
    this.map?.remove();
    this.map = null;
  }

  setTab(tab: ActiveTab): void {
    this.activeTab.set(tab);
    if (tab === 'map') {
      setTimeout(() => this.map?.invalidateSize(), 0);
    } else if (tab === 'missions') {
      this.loadMissionsAndAssets();
    } else if (tab === 'audit' && this.auth.canViewAudit()) {
      this.loadAudit(0);
    }
  }

  triggerDemo(kind: 'traffic' | 'intrusion' | 'distress'): void {
    const call$ =
      kind === 'traffic'
        ? this.api.triggerDemoTraffic()
        : kind === 'intrusion'
          ? this.api.triggerDemoIntrusion()
          : this.api.triggerDemoDistress();

    const labels = {
      traffic: 'Traffico mercantile extra generato',
      intrusion: 'Intrusione in zona interdetta simulata!',
      distress: 'Segnale di avaria/distress simulato!',
    };

    call$.subscribe({
      next: () => this.showToast(labels[kind], 'ok'),
      error: (err) => this.showToast(err?.error?.error || 'Errore scenario demo', 'err'),
    });
  }

  authorizeInterception(): void {
    const vessel = this.selectedVessel();
    if (!vessel) {
      return;
    }

    this.api
      .dispatchIntercept({
        targetVesselId: vessel.id,
        targetVesselMmsi: vessel.mmsi,
        targetVesselName: vessel.name,
        type: vessel.status === 'SUSPICIOUS' ? 'SEARCH_AND_RESCUE' : 'INTERCEPTION',
        priority: vessel.status === 'HOSTILE' ? 'CRITICAL' : 'HIGH',
        assetId: this.selectedAssetId,
        notes: this.interceptNotes.trim() || `Intercettazione su ${vessel.name} (${vessel.mmsi})`,
      })
      .subscribe({
        next: (mission) => {
          this.showToast(`Missione ${mission.missionCode} autorizzata (${mission.asset.callsign})`, 'ok');
          this.interceptNotes = '';
          this.selectedAssetId = null;
          this.loadMissionsAndAssets();
        },
        error: (err) => this.showToast(err?.error?.error || 'Intercettazione rifiutata', 'err'),
      });
  }

  changeMissionStatus(mission: Mission, status: MissionStatus): void {
    this.api.updateMissionStatus(mission.id, status).subscribe({
      next: () => {
        this.loadMissionsAndAssets();
        if (status === 'IN_PROGRESS') {
          this.showToast(`Missione ${mission.missionCode} avviata (${mission.asset.callsign})`, 'ok');
          this.setTab('map');
          const target = this.stream.vessels().find((v) => v.mmsi === mission.targetVesselMmsi);
          if (target) {
            this.focusVessel(target);
          }
        } else if (status === 'COMPLETED') {
          this.api.resolveVessel(mission.targetVesselId).subscribe({
            next: (resolved) => {
              this.showToast(
                `Missione ${mission.missionCode} completata: ${resolved.name} ripristinata (NORMAL)`,
                'ok'
              );
              this.setTab('map');
              this.focusVessel(resolved);
            },
            error: () =>
              this.showToast(`Missione ${mission.missionCode} -> COMPLETED`, 'ok'),
          });
        } else {
          this.showToast(`Missione ${mission.missionCode} -> ${status}`, 'ok');
        }
      },
      error: (err) => this.showToast(err?.error?.error || 'Aggiornamento stato fallito', 'err'),
    });
  }

  loadAudit(page: number): void {
    this.auditPageIndex.set(page);
    this.api.getAuditLogs(page, 15, this.auditActionFilter, this.auditOutcomeFilter).subscribe({
      next: (res) => this.auditPage.set(res),
      error: (err) => this.showToast(err?.error?.error || 'Errore caricamento Audit Log', 'err'),
    });
  }

  focusVessel(vessel: Vessel): void {
    this.selectedVessel.set(vessel);
    this.map?.flyTo([vessel.latitude, vessel.longitude], 8, { duration: 0.7 });
  }

  availableAssets(): Asset[] {
    return this.assets().filter((a) => a.status === 'AVAILABLE');
  }

  private loadMissionsAndAssets(): void {
    this.api.getMissions().subscribe({ next: (list) => this.missions.set(list) });
    this.api.getAssets().subscribe({ next: (list) => this.assets.set(list) });
  }

  private pollHealth(): void {
    this.api.getGatewayHealth().subscribe({
      next: (res) => this.gatewayHealth.set(res.status === 'UP' ? 'UP' : 'DOWN'),
      error: () => this.gatewayHealth.set('DOWN'),
    });
  }

  private initMap(): void {
    if (!this.mapContainer || this.map) {
      return;
    }

    this.map = L.map(this.mapContainer.nativeElement, {
      center: [37.2, 14.5],
      zoom: 6,
      zoomControl: true,
    });

    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap contributors',
      maxZoom: 19,
    }).addTo(this.map);
  }

  private renderZones(list: RestrictedZone[]): void {
    if (!this.map) {
      return;
    }
    this.zoneLayers.forEach((p) => p.remove());
    this.zoneLayers.length = 0;

    for (const zone of list) {
      const color =
        zone.riskLevel === 'CRITICAL_DEFENSE'
          ? '#ef4444'
          : zone.riskLevel === 'RESTRICTED'
            ? '#f59e0b'
            : '#38bdf8';

      const poly = L.polygon(zone.coordinates, {
        color,
        weight: 1.5,
        fillColor: color,
        fillOpacity: 0.16,
      })
        .bindPopup(`<strong>${zone.name}</strong><br/>Livello: ${zone.riskLevel}<br/>${zone.description}`)
        .addTo(this.map);

      this.zoneLayers.push(poly);
    }
  }

  private syncVesselMarkers(list: Vessel[]): void {
    if (!this.map) {
      return;
    }

    const activeMmsis = new Set<string>();
    for (const vessel of list) {
      activeMmsis.add(vessel.mmsi);
      const color = this.vesselColor(vessel);
      const existing = this.vesselMarkers.get(vessel.mmsi);
      const popupHtml = `<strong>${vessel.name}</strong><br/>MMSI: ${vessel.mmsi}<br/>Tipo: ${vessel.type}<br/>Stato: ${vessel.status}<br/>Velocità: ${vessel.speedKnots.toFixed(1)} kn · Rotta: ${vessel.headingDegrees.toFixed(0)}°`;

      if (existing) {
        existing.setLatLng([vessel.latitude, vessel.longitude]);
        existing.setStyle({ color, fillColor: color });
        existing.setPopupContent(popupHtml);
      } else {
        const marker = L.circleMarker([vessel.latitude, vessel.longitude], {
          radius: vessel.status === 'HOSTILE' ? 8 : 6,
          color,
          fillColor: color,
          fillOpacity: 0.85,
          weight: 2,
        })
          .bindPopup(popupHtml)
          .on('click', () => this.selectedVessel.set(vessel))
          .addTo(this.map);

        this.vesselMarkers.set(vessel.mmsi, marker);
      }
    }

    for (const [mmsi, marker] of this.vesselMarkers.entries()) {
      if (!activeMmsis.has(mmsi)) {
        marker.remove();
        this.vesselMarkers.delete(mmsi);
      }
    }
  }

  private syncMissionOverlays(missions: Mission[], vessels: Vessel[]): void {
    if (!this.map) {
      return;
    }

    const activeIds = new Set<number>();

    for (const mission of missions) {
      if (mission.status !== 'AUTHORIZED' && mission.status !== 'IN_PROGRESS') {
        continue;
      }

      const target = vessels.find((v) => v.mmsi === mission.targetVesselMmsi);
      if (!target) {
        continue;
      }

      activeIds.add(mission.id);
      const base = this.resolveBaseCoords(mission.asset.baseLocation);
      const targetPos: L.LatLngTuple = [target.latitude, target.longitude];
      const color = mission.status === 'IN_PROGRESS' ? '#a855f7' : '#f59e0b';
      const existing = this.missionOverlays.get(mission.id);

      if (existing) {
        if (mission.status === 'AUTHORIZED') {
          existing.progress = 0;
        }
        const assetPos = this.interpolatePos(base, targetPos, existing.progress);
        existing.routeLine.setLatLngs([assetPos, targetPos]);
        existing.routeLine.setStyle({ color });
        existing.targetRing.setLatLng(targetPos);
        existing.targetRing.setStyle({ color });
        existing.assetMarker.setLatLng(assetPos);
        existing.assetMarker.setStyle({ fillColor: color });
        existing.assetMarker.setTooltipContent(this.buildAssetLabel(mission, existing.progress));
      } else {
        const initialProgress = mission.status === 'IN_PROGRESS' ? 0.05 : 0;
        const assetPos = this.interpolatePos(base, targetPos, initialProgress);

        const routeLine = L.polyline([assetPos, targetPos], {
          color,
          weight: 2,
          dashArray: '6 6',
          opacity: 0.85,
          interactive: false,
        }).addTo(this.map);

        const targetRing = L.circleMarker(targetPos, {
          radius: 13,
          color,
          fill: false,
          weight: 2,
          dashArray: '4 3',
          interactive: false,
        }).addTo(this.map);

        const assetMarker = L.circleMarker(assetPos, {
          radius: 7,
          color: '#ffffff',
          fillColor: color,
          fillOpacity: 1,
          weight: 2,
        })
          .bindTooltip(this.buildAssetLabel(mission, initialProgress), {
            permanent: true,
            direction: 'top',
            offset: [0, -8],
            className: 'asset-tooltip',
          })
          .bindPopup(
            `<strong>${mission.asset.callsign} — ${mission.asset.name}</strong><br/>Missione: ${mission.missionCode}<br/>Base: ${mission.asset.baseLocation}<br/>Bersaglio: ${mission.targetVesselName}`
          )
          .addTo(this.map);

        this.missionOverlays.set(mission.id, {
          routeLine,
          targetRing,
          assetMarker,
          progress: initialProgress,
        });
      }
    }

    // Rimuove overlay di missioni completate o annullate
    for (const [id, overlay] of this.missionOverlays.entries()) {
      if (!activeIds.has(id)) {
        overlay.routeLine.remove();
        overlay.targetRing.remove();
        overlay.assetMarker.remove();
        this.missionOverlays.delete(id);
      }
    }
  }

  private advanceInterceptors(): void {
    if (!this.map || this.missionOverlays.size === 0) {
      return;
    }

    const vessels = this.stream.vessels();
    for (const mission of this.missions()) {
      if (mission.status !== 'IN_PROGRESS') {
        continue;
      }

      const overlay = this.missionOverlays.get(mission.id);
      const target = vessels.find((v) => v.mmsi === mission.targetVesselMmsi);
      if (!overlay || !target) {
        continue;
      }

      const step = Math.max(0.015, Math.min(0.06, mission.asset.maxSpeedKnots / 3500));
      overlay.progress = Math.min(1, overlay.progress + step);

      const base = this.resolveBaseCoords(mission.asset.baseLocation);
      const targetPos: L.LatLngTuple = [target.latitude, target.longitude];
      const assetPos = this.interpolatePos(base, targetPos, overlay.progress);

      overlay.assetMarker.setLatLng(assetPos);
      overlay.routeLine.setLatLngs([assetPos, targetPos]);
      overlay.assetMarker.setTooltipContent(this.buildAssetLabel(mission, overlay.progress));
    }
  }

  private resolveBaseCoords(baseLocation: string): L.LatLngTuple {
    const loc = baseLocation.toLowerCase();
    if (loc.includes('sigonella')) return [37.402, 14.922];
    if (loc.includes('catania')) return [37.467, 15.066];
    if (loc.includes('augusta')) return [37.228, 15.220];
    if (loc.includes('lampedusa')) return [35.500, 12.606];
    if (loc.includes('taranto')) return [40.464, 17.230];
    return [37.228, 15.220];
  }

  private interpolatePos(from: L.LatLngTuple, to: L.LatLngTuple, progress: number): L.LatLngTuple {
    return [
      from[0] + (to[0] - from[0]) * progress,
      from[1] + (to[1] - from[1]) * progress,
    ];
  }

  private buildAssetLabel(mission: Mission, progress: number): string {
    if (mission.status === 'AUTHORIZED') {
      return `${mission.asset.callsign} · STANDBY`;
    }
    return progress >= 1
      ? `${mission.asset.callsign} · ON TARGET`
      : `${mission.asset.callsign} · INTERCEPT`;
  }

  private vesselColor(v: Vessel): string {
    if (v.status === 'HOSTILE') return '#ef4444';
    if (v.status === 'SUSPICIOUS') return '#f59e0b';
    if (v.status === 'INTERCEPTED') return '#a855f7';
    if (v.type === 'MILITARY_PATROL') return '#38bdf8';
    return '#10b981';
  }

  private showToast(text: string, type: 'ok' | 'err'): void {
    this.toast.set({ text, type });
    setTimeout(() => this.toast.set(null), 4000);
  }
}