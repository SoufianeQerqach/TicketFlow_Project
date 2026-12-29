import { Routes } from '@angular/router';
import { authGuard, organizerGuard } from './guards/auth.guard';
import { AdminConsoleComponent } from './pages/admin-console/admin-console.component';
import { AssistantComponent } from './pages/assistant/assistant.component';
import { CatalogComponent } from './pages/catalog/catalog.component';
import { EventDetailComponent } from './pages/event-detail/event-detail.component';
import { LoginComponent } from './pages/login/login.component';
import { MyBookingsComponent } from './pages/my-bookings/my-bookings.component';
import { MyTicketsComponent } from './pages/my-tickets/my-tickets.component';
import { PaymentComponent } from './pages/payment/payment.component';
import { RegisterComponent } from './pages/register/register.component';

export const routes: Routes = [
  { path: '', component: CatalogComponent },
  { path: 'events/:id', component: EventDetailComponent },
  { path: 'assistant', component: AssistantComponent },
  { path: 'login', component: LoginComponent },
  { path: 'register', component: RegisterComponent },
  { path: 'me/bookings', component: MyBookingsComponent, canActivate: [authGuard] },
  { path: 'me/pay/:bookingId', component: PaymentComponent, canActivate: [authGuard] },
  { path: 'me/tickets', component: MyTicketsComponent, canActivate: [authGuard] },
  { path: 'admin', component: AdminConsoleComponent, canActivate: [organizerGuard] },
  { path: '**', redirectTo: '' },
];
