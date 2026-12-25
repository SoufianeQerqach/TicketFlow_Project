export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface EventSummary {
  id: number;
  title: string;
  summary: string;
  description: string;
  category: string;
  venue: string;
  organizerName: string;
  startsAt: string;
  price: number;
  capacity: number;
  status: 'DRAFT' | 'PUBLISHED' | 'CLOSED' | 'ARCHIVED';
  createdAt?: string;
}

export interface EventCreatePayload {
  title: string;
  summary: string;
  description: string;
  category: string;
  venue: string;
  organizerName: string;
  startsAt: string;
  price: number;
  capacity: number;
}

export interface TicketTier {
  id: number;
  eventId: number;
  name: string;
  price: number;
  capacity: number;
}

export interface Booking {
  id: number;
  eventId: number;
  eventTitle: string;
  customerId: number;
  ticketCategory: string;
  quantity: number;
  unitPrice: number;
  totalPrice: number;
  status: 'PENDING' | 'CONFIRMED' | 'CANCELLED' | 'EXPIRED';
  expiresAt?: string;
  confirmedAt?: string;
  createdAt: string;
}

export interface PaymentAttempt {
  id: number;
  bookingId: number;
  customerId: number;
  amount: number;
  currency: string;
  status: 'PENDING' | 'SUCCEEDED' | 'FAILED' | 'CANCELLED' | 'REFUNDED';
  failureReason?: string;
}

export interface TicketItem {
  id: number;
  bookingId: number;
  eventId: number;
  controlCode: string;
  status: 'VALID' | 'USED' | 'VOID';
  issuedAt: string;
}

export interface CustomerProfile {
  id: number;
  firstName: string;
  lastName: string;
  email: string;
  phone?: string;
  emailNotificationsEnabled: boolean;
  telegramNotificationsEnabled: boolean;
  status: string;
}

export interface SalesSummaryReport {
  generatedAt: string;
  totalBookings: number;
  pendingBookings: number;
  confirmedBookings: number;
  cancelledBookings: number;
  expiredBookings: number;
  confirmedSeats: number;
  confirmedRevenue: number;
  trackedEvents: number;
}
