# Reproducible end-to-end TicketFlow demonstration script (§9.1) for Windows PowerShell
# Requires the local Docker Compose stack running (Gateway :8080, Keycloak :8180).
$ErrorActionPreference = "Stop"

$GatewayUrl  = if ($env:GATEWAY_URL) { $env:GATEWAY_URL } else { "http://localhost:8080" }
$KeycloakUrl = if ($env:KEYCLOAK_URL) { $env:KEYCLOAK_URL } else { "http://localhost:8180" }
$Realm       = if ($env:KEYCLOAK_REALM) { $env:KEYCLOAK_REALM } else { "ticketflow" }
$ClientId    = if ($env:KEYCLOAK_CLIENT_ID) { $env:KEYCLOAK_CLIENT_ID } else { "ticketflow-cli" }

function Get-Token($Username, $Password) {
    $resp = Invoke-RestMethod -Method Post `
        -Uri "$KeycloakUrl/realms/$Realm/protocol/openid-connect/token" `
        -ContentType "application/x-www-form-urlencoded" `
        -Body @{
            grant_type = "password"
            client_id  = $ClientId
            username   = $Username
            password   = $Password
        }
    return $resp.access_token
}

Write-Host "1) Checking Gateway health..."
Invoke-RestMethod -Uri "$GatewayUrl/actuator/health" | ConvertTo-Json -Compress

Write-Host "2) Obtaining demo tokens from Keycloak..."
$OrgToken    = Get-Token "organizer" "organizer123"
$ClientToken = Get-Token "client" "client123"
$AdminToken  = Get-Token "admin" "admin123"

Write-Host "3) Organizer creates and publishes a synthetic event..."
$StartsAt = (Get-Date).ToUniversalTime().AddDays(30).ToString("yyyy-MM-ddTHH:mm:ssZ")
$EventBody = @{
    title         = "TicketFlow Demo Night"
    summary       = "Synthetic E2E event"
    description   = "Demo concert"
    category      = "MUSIC"
    venue         = "Casablanca"
    organizerName = "TicketFlow Demo"
    startsAt      = $StartsAt
    price         = 150.00
    capacity      = 50
} | ConvertTo-Json

$Event = Invoke-RestMethod -Method Post -Uri "$GatewayUrl/api/v1/events" `
    -Headers @{ Authorization = "Bearer $OrgToken" } -ContentType "application/json" -Body $EventBody
$Published = Invoke-RestMethod -Method Post -Uri "$GatewayUrl/api/v1/events/$($Event.id)/publish" `
    -Headers @{ Authorization = "Bearer $OrgToken" }
Write-Host "   Published event #$($Published.id) ($($Published.status))"

Write-Host "4) Visitor queries public catalog..."
$PublicEvent = Invoke-RestMethod -Uri "$GatewayUrl/api/v1/events/$($Event.id)"
Write-Host "   Public event: $($PublicEvent.title) - $($PublicEvent.price) MAD"

Write-Host "5) Client creates a booking with Idempotency-Key..."
$BookingBody = @{ eventId = $Event.id; customerId = 1; quantity = 2 } | ConvertTo-Json
$Booking = Invoke-RestMethod -Method Post -Uri "$GatewayUrl/api/v1/bookings" `
    -Headers @{ Authorization = "Bearer $ClientToken"; "Idempotency-Key" = "demo-$([DateTimeOffset]::UtcNow.ToUnixTimeSeconds())" } `
    -ContentType "application/json" -Body $BookingBody
Write-Host "   Created booking #$($Booking.id) ($($Booking.status))"

Write-Host "6) Waiting for PaymentAttempt and simulating SUCCESS..."
Start-Sleep -Seconds 2
$Payments = Invoke-RestMethod -Uri "$GatewayUrl/api/v1/payments?bookingId=$($Booking.id)" `
    -Headers @{ Authorization = "Bearer $AdminToken" }
$PaymentId = $Payments.content[0].id
$Paid = Invoke-RestMethod -Method Post -Uri "$GatewayUrl/api/v1/payments/$PaymentId/simulate" `
    -Headers @{ Authorization = "Bearer $ClientToken" } -ContentType "application/json" -Body '{"scenario":"SUCCESS"}'
Write-Host "   Payment #$($Paid.id) -> $($Paid.status)"

Write-Host "7) Waiting for booking confirmation and ticket issuance..."
Start-Sleep -Seconds 2
$Tickets = Invoke-RestMethod -Uri "$GatewayUrl/api/v1/me/tickets" `
    -Headers @{ Authorization = "Bearer $ClientToken" }
$TicketCode = $Tickets.content[0].controlCode
Write-Host "   Issued ticket control code: $TicketCode"

Write-Host "8) Public ticket verification and organizer gate scan..."
$Verify = Invoke-RestMethod -Uri "$GatewayUrl/api/v1/tickets/verify/$TicketCode"
Write-Host "   Verify before scan: $($Verify.status)"
$Used = Invoke-RestMethod -Method Post -Uri "$GatewayUrl/api/v1/tickets/verify/$TicketCode/use" `
    -Headers @{ Authorization = "Bearer $OrgToken" }
Write-Host "   Verify after scan: $($Used.status)"

Write-Host "Demo E2E completed successfully."
