import { Injectable, signal } from '@angular/core';
import { Client } from '@stomp/stompjs';
import { WS_BROKER_URL } from '../config/api.config';
import { TacticalAlert, Vessel } from '../models/aegis.models';

@Injectable({ providedIn: 'root' })
export class VesselStreamService {
  private client: Client | null = null;

  readonly vessels = signal<Vessel[]>([]);
  readonly alerts = signal<TacticalAlert[]>([]);
  readonly connected = signal<boolean>(false);

  connect(): void {
    if (this.client?.active) {
      return;
    }

    this.client = new Client({
      brokerURL: WS_BROKER_URL,
      reconnectDelay: 3000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        this.connected.set(true);

        this.client?.subscribe('/topic/vessels', (frame) => {
          try {
            const list = JSON.parse(frame.body) as Vessel[];
            this.vessels.set(list);
          } catch {
            // Ignora payload malformati
          }
        });

        this.client?.subscribe('/topic/alerts', (frame) => {
          try {
            const alert = JSON.parse(frame.body) as TacticalAlert;
            this.alerts.update((prev) => [alert, ...prev].slice(0, 30));
          } catch {
            // Ignora payload malformati
          }
        });
      },
      onDisconnect: () => this.connected.set(false),
      onWebSocketClose: () => this.connected.set(false),
      onStompError: () => this.connected.set(false),
    });

    this.client.activate();
  }

  disconnect(): void {
    this.client?.deactivate();
    this.client = null;
    this.connected.set(false);
  }

  setInitialVessels(list: Vessel[]): void {
    this.vessels.set(list);
  }

  clearAlerts(): void {
    this.alerts.set([]);
  }
}