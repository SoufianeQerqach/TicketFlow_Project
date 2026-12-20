package com.ticketflow.eventservice.entities;

/**
 * Life cycle of an event (FR-004):
 * DRAFT -> PUBLISHED -> CLOSED -> ARCHIVED (a DRAFT may also be archived directly).
 * Only PUBLISHED events are exposed on public endpoints (FR-001, FR-003).
 */
public enum EventStatus {
    DRAFT,
    PUBLISHED,
    CLOSED,
    ARCHIVED
}
