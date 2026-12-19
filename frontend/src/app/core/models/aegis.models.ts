export type UserRole = 'OPERATOR' | 'COMMANDER' | 'SUPER_ADMIN';

export interface AuthResponse {
  token: string;
  email: string;
  fullName: string;
  role: UserRole;
  tokenType: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface RegisterRequest {
  fullName: string;
  email: string;
  password: string;
  role: UserRole;
}

export type VesselType =
  | 'CARGO'
  | 'TANKER'
  | 'MILITARY_PATROL'
  | 'FISHING'
  | 'SUSPECT_VESSEL'
  | 'UNKNOWN';

export type VesselStatus = 'NORMAL' | 'SUSPICIOUS' | 'INTERCEPTED' | 'HOSTILE';

export interface Vessel {
  id: number;
  mmsi: string;
  name: string;
  type: VesselType;
  flag: string;
  status: VesselStatus;
  speedKnots: number;
  headingDegrees: number;
  latitude: number;
  longitude: number;
  lastUpdated: string;
}

export type RiskLevel = 'MONITORED' | 'RESTRICTED' | 'CRITICAL_DEFENSE';

export interface RestrictedZone {
  id: number;
  name: string;
  description: string;
  riskLevel: RiskLevel;
  coordinates: [number, number][];
}

export interface TacticalAlert {
  vesselMmsi: string;
  vesselName: string;
  zoneName: string;
  riskLevel: RiskLevel;
  latitude: number;
  longitude: number;
  message: string;
  timestamp: string;
}

export type AssetType = 'PATROL_VESSEL' | 'HELICOPTER' | 'MARITIME_DRONE' | 'FRIGATE';
export type AssetStatus = 'AVAILABLE' | 'DEPLOYED' | 'MAINTENANCE';

export interface Asset {
  id: number;
  callsign: string;
  name: string;
  type: AssetType;
  status: AssetStatus;
  baseLocation: string;
  maxSpeedKnots: number;
  createdAt: string;
}

export type MissionType = 'INTERCEPTION' | 'SEARCH_AND_RESCUE' | 'SURVEILLANCE';
export type MissionPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
export type MissionStatus = 'AUTHORIZED' | 'IN_PROGRESS' | 'COMPLETED' | 'ABORTED';

export interface Mission {
  id: number;
  missionCode: string;
  targetVesselId: number;
  targetVesselMmsi: string;
  targetVesselName: string;
  type: MissionType;
  priority: MissionPriority;
  status: MissionStatus;
  asset: Asset;
  authorizedByUserId: number;
  authorizedByEmail: string;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface InterceptRequest {
  targetVesselId: number;
  targetVesselMmsi: string;
  targetVesselName: string;
  type?: MissionType;
  priority?: MissionPriority;
  assetId?: number | null;
  notes?: string;
}

export type AuditOutcome = 'SUCCESS' | 'DENIED' | 'FAILURE';

export interface AuditLog {
  id: number;
  userId: number | null;
  userEmail: string | null;
  userRole: string;
  action: string;
  resourceType: string | null;
  resourceId: string | null;
  outcome: AuditOutcome;
  details: string | null;
  sourceIp: string | null;
  timestamp: string;
}

export interface AuditPageResponse {
  content: AuditLog[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface HealthResponse {
  status: string;
}