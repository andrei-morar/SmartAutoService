export type Vehicle = {
  id?: string | number;
  vehicleId?: string | number;
  vin?: string;
  engineCode?: string;
  mileage?: number;
  make?: string;
  brand?: string;
  model?: string;
  year?: string | number;
  licensePlate?: string;
  registrationNumber?: string;
  plate?: string;
  [key: string]: unknown;
};

export type Appointment = {
  id?: string | number;
  appointmentId?: string | number;
  vehicleId?: string | number;
  vehicle?: Vehicle | string;
  scheduledAt?: string;
  status?: string;
  clientSymptoms?: string;
  rawObdCodes?: string | string[];
  [key: string]: unknown;
};

export type Invoice = {
  id?: string | number;
  invoiceId?: string | number;
  vehicleId?: string | number;
  vehicle?: Vehicle | string;
  appointmentId?: string | number;
  status?: string;
  paymentStatus?: string;
  type?: string;
  totalAmount?: number | string;
  total?: number | string;
  amount?: number | string;
  currency?: string;
  createdAt?: string;
  issuedAt?: string;
  email?: string;
  clientEmail?: string;
  [key: string]: unknown;
};
