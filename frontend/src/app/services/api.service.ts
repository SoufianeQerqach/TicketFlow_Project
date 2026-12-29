import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import {
  AssistantReply,
  Booking,
  CustomerProfile,
  EventCreatePayload,
  EventSummary,
  PageResponse,
  PaymentAttempt,
  SalesSummaryReport,
  TelegramLinkCode,
  TelegramLinkStatus,
  TicketItem,
  TicketTier,
} from '../models/ticketflow.models';

export interface EventSearchParams {
  q?: string;
  category?: string;
  venue?: string;
  minPrice?: number | null;
  maxPrice?: number | null;
  page?: number;
  size?: number;
}

/** Centralized HTTP client calling ONLY the API Gateway (§6.2). */
@Injectable({ providedIn: 'root' })
export class TicketFlowApiService {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiBaseUrl;

  searchPublicEvents(filter: EventSearchParams = {}): Observable<PageResponse<EventSummary>> {
    let params = new HttpParams()
      .set('page', String(filter.page ?? 0))
      .set('size', String(filter.size ?? 12));
    if (filter.q?.trim()) params = params.set('q', filter.q.trim());
    if (filter.category?.trim()) params = params.set('category', filter.category.trim());
    if (filter.venue?.trim()) params = params.set('venue', filter.venue.trim());
    if (filter.minPrice != null) params = params.set('minPrice', String(filter.minPrice));
    if (filter.maxPrice != null) params = params.set('maxPrice', String(filter.maxPrice));
    return this.http.get<PageResponse<EventSummary>>(`${this.base}/events`, { params });
  }

  getPublicEvent(id: number): Observable<EventSummary> {
    return this.http.get<EventSummary>(`${this.base}/events/${id}`);
  }

  getPublicEventTiers(id: number): Observable<TicketTier[]> {
    return this.http.get<TicketTier[]>(`${this.base}/events/${id}/tiers`);
  }

  createBooking(
    payload: { eventId: number; customerId: number; ticketCategory: string; quantity: number },
    idempotencyKey: string
  ): Observable<Booking> {
    const headers = new HttpHeaders({ 'Idempotency-Key': idempotencyKey });
    return this.http.post<Booking>(`${this.base}/bookings`, payload, { headers });
  }

  getBooking(id: number): Observable<Booking> {
    return this.http.get<Booking>(`${this.base}/bookings/${id}`);
  }

  getMyBookings(page = 0, size = 20): Observable<PageResponse<Booking>> {
    const params = new HttpParams().set('page', String(page)).set('size', String(size));
    return this.http.get<PageResponse<Booking>>(`${this.base}/me/bookings`, { params });
  }

  cancelBooking(id: number): Observable<Booking> {
    return this.http.post<Booking>(`${this.base}/bookings/${id}/cancel`, {});
  }

  listAllPayments(page = 0, size = 20): Observable<PageResponse<PaymentAttempt>> {
    const params = new HttpParams().set('page', String(page)).set('size', String(size));
    return this.http.get<PageResponse<PaymentAttempt>>(`${this.base}/payments`, { params });
  }

  refundPayment(paymentId: number): Observable<PaymentAttempt> {
    return this.http.post<PaymentAttempt>(`${this.base}/payments/${paymentId}/refund`, {});
  }

  getPaymentByBooking(bookingId: number): Observable<PaymentAttempt> {
    return this.http.get<PaymentAttempt>(`${this.base}/payments/booking/${bookingId}`);
  }

  simulatePayment(paymentId: number, scenario: 'SUCCESS' | 'FAILURE' | 'CANCEL'): Observable<PaymentAttempt> {
    return this.http.post<PaymentAttempt>(`${this.base}/payments/${paymentId}/simulate`, { scenario });
  }

  getMyTickets(page = 0, size = 20): Observable<PageResponse<TicketItem>> {
    const params = new HttpParams().set('page', String(page)).set('size', String(size));
    return this.http.get<PageResponse<TicketItem>>(`${this.base}/me/tickets`, { params });
  }

  getMyProfile(): Observable<CustomerProfile> {
    return this.http.get<CustomerProfile>(`${this.base}/me/profile`);
  }

  updateMyPreferences(emailNotificationsEnabled: boolean, telegramNotificationsEnabled: boolean): Observable<CustomerProfile> {
    return this.http.put<CustomerProfile>(`${this.base}/me/preferences`, {
      emailNotificationsEnabled,
      telegramNotificationsEnabled,
    });
  }

  listAdminEvents(page = 0, size = 20): Observable<PageResponse<EventSummary>> {
    const params = new HttpParams().set('page', String(page)).set('size', String(size));
    return this.http.get<PageResponse<EventSummary>>(`${this.base}/admin/events`, { params });
  }

  createEvent(payload: EventCreatePayload): Observable<EventSummary> {
    return this.http.post<EventSummary>(`${this.base}/events`, payload);
  }

  publishEvent(id: number): Observable<EventSummary> {
    return this.http.post<EventSummary>(`${this.base}/events/${id}/publish`, {});
  }

  closeEvent(id: number): Observable<EventSummary> {
    return this.http.post<EventSummary>(`${this.base}/events/${id}/close`, {});
  }

  archiveEvent(id: number): Observable<EventSummary> {
    return this.http.post<EventSummary>(`${this.base}/events/${id}/archive`, {});
  }

  getSalesSummary(): Observable<SalesSummaryReport> {
    return this.http.get<SalesSummaryReport>(`${this.base}/admin/reports/summary`);
  }

  generateTelegramLinkCode(): Observable<TelegramLinkCode> {
    return this.http.post<TelegramLinkCode>(`${this.base}/me/telegram/link-code`, {});
  }

  getTelegramLinkStatus(): Observable<TelegramLinkStatus> {
    return this.http.get<TelegramLinkStatus>(`${this.base}/me/telegram`);
  }

  revokeTelegramLink(): Observable<void> {
    return this.http.delete<void>(`${this.base}/me/telegram`);
  }

  chatAssistant(sessionId: string, message: string): Observable<AssistantReply> {
    return this.http.post<AssistantReply>(`${this.base}/assistant/chat`, { sessionId, message });
  }

  resetAssistantContext(sessionId: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/assistant/context/${encodeURIComponent(sessionId)}`);
  }

  register(payload: {
    username: string;
    firstName: string;
    lastName: string;
    email: string;
    phone?: string;
    password: string;
  }): Observable<CustomerProfile> {
    return this.http.post<CustomerProfile>(`${this.base}/customers/register`, payload);
  }
}
