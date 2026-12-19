import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../config/api.config';
import {
  Asset,
  AuditOutcome,
  AuditPageResponse,
  HealthResponse,
  InterceptRequest,
  Mission,
  MissionStatus,
  RestrictedZone,
  Vessel,
} from '../models/aegis.models';

@Injectable({ providedIn: 'root' })
export class OpsApiService {
  private readonly http = inject(HttpClient);

  getGatewayHealth(): Observable<HealthResponse> {
    return this.http.get<HealthResponse>(`${API_BASE_URL}/actuator/health`);
  }

  getVessels(): Observable<Vessel[]> {
    return this.http.get<Vessel[]>(`${API_BASE_URL}/api/vessels`);
  }

    resolveVessel(vesselId: number): Observable<Vessel> {
    return this.http.post<Vessel>(`${API_BASE_URL}/api/vessels/${vesselId}/resolve`, {});
  }

  getZones(): Observable<RestrictedZone[]> {
    return this.http.get<RestrictedZone[]>(`${API_BASE_URL}/api/zones`);
  }

  triggerDemoTraffic(): Observable<unknown> {
    return this.http.post(`${API_BASE_URL}/api/demo/traffic`, {});
  }

  triggerDemoIntrusion(): Observable<unknown> {
    return this.http.post(`${API_BASE_URL}/api/demo/intrusion`, {});
  }

  triggerDemoDistress(): Observable<unknown> {
    return this.http.post(`${API_BASE_URL}/api/demo/distress`, {});
  }

  getMissions(): Observable<Mission[]> {
    return this.http.get<Mission[]>(`${API_BASE_URL}/api/missions`);
  }

  getAssets(): Observable<Asset[]> {
    return this.http.get<Asset[]>(`${API_BASE_URL}/api/assets`);
  }

  dispatchIntercept(request: InterceptRequest): Observable<Mission> {
    return this.http.post<Mission>(`${API_BASE_URL}/api/missions/intercept`, request);
  }

  updateMissionStatus(missionId: number, status: MissionStatus, notes?: string): Observable<Mission> {
    return this.http.put<Mission>(`${API_BASE_URL}/api/missions/${missionId}/status`, {
      status,
      notes,
    });
  }

  getAuditLogs(
    page = 0,
    size = 15,
    action?: string,
    outcome?: AuditOutcome | ''
  ): Observable<AuditPageResponse> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (action && action.trim()) {
      params = params.set('action', action.trim());
    }
    if (outcome) {
      params = params.set('outcome', outcome);
    }
    return this.http.get<AuditPageResponse>(`${API_BASE_URL}/api/audit`, { params });
  }
}