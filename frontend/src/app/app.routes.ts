import { Routes } from '@angular/router';
import { AdminConsoleComponent } from './pages/admin-console/admin-console.component';
import { AssistantComponent } from './pages/assistant/assistant.component';
import { CatalogComponent } from './pages/catalog/catalog.component';
import { EventDetailComponent } from './pages/event-detail/event-detail.component';
import { LoginComponent } from './pages/login/login.component';
import { MyBookingsComponent } from './pages/my-bookings/my-bookings.component';
import { MyTicketsComponent } from './pages/my-tickets/my-tickets.component';

export const routes: Routes = [
  { path: '', component: CatalogComponent },
  { path: 'events/:id', component: EventDetailComponent },
  { path: 'assistant', component: AssistantComponent },
  { path: 'login', component: LoginComponent },
  { path: 'me/bookings', component: MyBookingsComponent },
  { path: 'me/tickets', component: MyTicketsComponent },
  { path: 'admin', component: AdminConsoleComponent },
  { path: '**', redirectTo: '' },
];
