import axios from "axios";

export const API_URL =
  process.env.EXPO_PUBLIC_API_URL || "http://localhost:8080/api";

const api = axios.create({
  baseURL: API_URL.replace(/\/+$/, ""),
  timeout: 12000,
  headers: { Accept: "application/json", "Content-Type": "application/json" },
});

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
  return collection<T>((await api.get("/vehicles")).data);
}

export async function getAppointments<T>(): Promise<T[]> {
  return collection<T>((await api.get("/appointments")).data);
}

export async function getInvoices<T>(): Promise<T[]> {
  return collection<T>((await api.get("/invoices")).data);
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
