import axios from "axios";

export const API_URL =
  process.env.EXPO_PUBLIC_API_URL || "http://localhost:8080/api";

const api = axios.create({
  baseURL: API_URL.replace(/\/+$/, ""),
  timeout: 12000,
  headers: { Accept: "application/json", "Content-Type": "application/json" },
});

export type AuthUser = {
  id: number;
  fullName: string;
  email: string;
  phone?: string;
  role: "CLIENT" | "MECHANIC" | "ADMIN";
};

export type AuthResponse = {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: AuthUser;
};

export type VinDecodeResult = {
  vin: string;
  make: string | null;
  model: string | null;
  year: number | null;
  engineCode: string | null;
  note: string;
};

export function setAccessToken(token?: string | null): void {
  if (token) {
    api.defaults.headers.common.Authorization = `Bearer ${token}`;
  } else {
    delete api.defaults.headers.common.Authorization;
  }
}

export async function registerClient(payload: {
  fullName: string;
  email: string;
  password: string;
  phone?: string;
}): Promise<AuthResponse> {
  return (await api.post("/auth/register", payload)).data as AuthResponse;
}

export async function login(payload: {
  email: string;
  password: string;
}): Promise<AuthResponse> {
  return (await api.post("/auth/login", payload)).data as AuthResponse;
}

export async function getCurrentUser(): Promise<AuthUser> {
  return (await api.get("/auth/me")).data as AuthUser;
}

function collection<T>(data: unknown): T[] {
  if (Array.isArray(data)) return data as T[];
  if (data && typeof data === "object") {
    const record = data as Record<string, unknown>;
    for (const key of ["content", "data", "items", "results"]) {
      if (Array.isArray(record[key])) return record[key] as T[];
    }
  }
  return [];
}

export async function getVehicles<T>(): Promise<T[]> {
  return collection<T>((await api.get("/vehicles/mine")).data);
}

export async function getAppointments<T>(): Promise<T[]> {
  return collection<T>((await api.get("/appointments/mine")).data);
}

export async function getInvoices<T>(): Promise<T[]> {
  return collection<T>((await api.get("/invoices/mine")).data);
}

export async function createVehicle<T>(vehicle: {
  vin: string;
  make: string;
  model: string;
  year: number;
  engineCode?: string;
  mileage: number;
}): Promise<T> {
  return (await api.post("/vehicles/mine", vehicle)).data as T;
}

export async function decodeVin(vin: string): Promise<VinDecodeResult> {
  return (await api.post("/vehicles/decode-vin", { vin, consent: true }, { timeout: 10000 }))
    .data as VinDecodeResult;
}

export async function createAppointment<T>(appointment: {
  vehicleId: string | number;
  scheduledAt: string;
  clientSymptoms: string;
  rawObdCodes: string;
}): Promise<T> {
  return (await api.post("/appointments", appointment)).data as T;
}

export function getErrorMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    if (error.response) {
      const detail =
        typeof error.response.data === "string"
          ? error.response.data
          : error.response.data?.message;
      return typeof detail === "string"
        ? detail
        : `The server returned ${error.response.status}. Please try again.`;
    }
    if (error.code === "ECONNABORTED") {
      return "The request timed out. Check your connection and try again.";
    }
    return "Could not reach the garage server. Check your LAN API URL and connection.";
  }
  return "Something went wrong. Please try again.";
}
