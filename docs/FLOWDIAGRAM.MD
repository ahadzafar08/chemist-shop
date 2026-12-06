Here is the Mermaid sequence diagram code for the complete Chemist Shop application:

mermaid

```mermaid

sequenceDiagram
    autonumber

    actor Owner
    actor Staff
    participant UI as React/Vite Frontend
    participant API as Spring Boot WebFlux Backend
    participant KC as Keycloak
    participant DB as PostgreSQL
    participant Docker as Docker Compose

    Note over Docker,DB: Local Development Environment

    Owner->>Docker: Start services
    Docker->>DB: Start PostgreSQL
    Docker->>KC: Start Keycloak
    Owner->>API: Run Spring Boot
    API->>DB: Run Flyway migrations
    Owner->>UI: Run npm run dev

    Note over Owner,KC: Authentication and Authorization

    Owner->>UI: Enter username and password
    UI->>API: Login request
    API->>KC: Authenticate user
    KC-->>API: Access token and user claims
    API->>API: Validate role and shop ID
    API-->>UI: Create local session
    UI-->>Owner: Display OWNER dashboard

    Staff->>UI: Sign in
    UI->>API: Login request
    API->>KC: Authenticate staff
    KC-->>API: Access token and claims
    API->>API: Validate STAFF role
    API-->>UI: Create local session
    UI-->>Staff: Display STAFF dashboard

    Note over Owner,DB: Medicine Catalog Management

    Owner->>UI: Add or edit medicine
    UI->>API: Submit medicine details
    API->>API: Validate input and shop identity
    API->>DB: Insert or update medicine
    DB-->>API: Save result
    API-->>UI: Return medicine details
    UI-->>Owner: Display updated catalog

    Note over Owner,DB: Supplier Purchase and Inventory

    Owner->>UI: Create supplier purchase
    UI->>API: Submit supplier and bill details
    API->>API: Validate supplier bill uniqueness
    API->>DB: Save purchase as DRAFT
    DB-->>API: Draft saved
    API-->>UI: Return draft confirmation
    UI-->>Owner: Display DRAFT purchase

    Note over Owner,DB: Draft does not change stock

    Owner->>UI: Confirm supplier purchase
    UI->>API: Confirm purchase request
    API->>DB: Begin transaction
    API->>DB: Lock and validate purchase
    API->>DB: Create batch inventory records
    API->>DB: Update purchase status to CONFIRMED
    API->>DB: Commit transaction
    DB-->>API: Confirmation successful
    API-->>UI: Return updated inventory
    UI-->>Owner: Display updated stock

    Staff->>UI: View inventory
    UI->>API: Request batch inventory
    API->>DB: Fetch shop-scoped batches
    DB-->>API: Return batch quantities and expiry
    API-->>UI: Return inventory
    UI-->>Staff: Display inventory

    Note over Owner,DB: Billing and Sales

    Owner->>UI: Create bill
    UI->>API: Request available medicines
    API->>DB: Fetch medicines and batches
    DB-->>API: Return available batches
    API-->>API: Select earliest-expiring eligible batch
    API-->>UI: Return billing options

    UI-->>Owner: Display billing form
    Owner->>UI: Add medicines and quantities
    UI->>API: Save bill as DRAFT
    API->>API: Validate quantities and pack rules
    API->>DB: Save bill and bill lines
    DB-->>API: Draft saved
    API-->>UI: Return draft bill
    UI-->>Owner: Display bill draft

    Owner->>UI: Confirm bill with payment method
    UI->>API: Confirm bill request
    API->>DB: Begin transaction
    API->>DB: Lock selected batches
    API->>API: Recheck expiry and stock
    API->>API: Calculate exact batch MRP total
    API->>DB: Deduct batch stock
    API->>DB: Record payment
    API->>DB: Update bill status and number
    API->>DB: Commit transaction
    DB-->>API: Sale confirmed
    API-->>UI: Return confirmed bill
    UI-->>Owner: Display saved bill

    Note over Owner,DB: Print and Save PDF

    Owner->>UI: Select Print / Save PDF
    UI->>API: Request saved bill details
    API->>DB: Fetch bill and payment details
    DB-->>API: Return saved bill
    API-->>UI: Return printable bill
    UI-->>Owner: Open browser print dialog
    Owner->>UI: Print or Save as PDF
    UI-->>Owner: Generate local print output

    Note over Owner,DB: Returns and Cancellations

    Owner->>UI: Record return
    UI->>API: Submit return request
    API->>DB: Begin transaction
    API->>DB: Validate bill, batch and return quantity
    API->>DB: Restore eligible pack stock
    API->>DB: Record cash refund
    API->>DB: Commit transaction
    DB-->>API: Return recorded
    API-->>UI: Return updated bill
    UI-->>Owner: Display return confirmation

    Owner->>UI: Cancel eligible bill
    UI->>API: Submit cancellation and reason
    API->>DB: Begin transaction
    API->>DB: Validate owner role and cancellation rules
    API->>DB: Restore original batch stock
    API->>DB: Record cash refund
    API->>DB: Mark bill CANCELLED
    API->>DB: Commit transaction
    DB-->>API: Cancellation successful
    API-->>UI: Return cancelled bill
    UI-->>Owner: Display cancellation status

    Note over UI,DB: Security and Data Integrity

    API->>API: Validate session and CSRF
    API->>API: Enforce shop-scoped access
    API->>API: Enforce OWNER and STAFF roles
    API->>DB: Execute transactional operations
    DB-->>API: Return database results

    Note over Owner,Staff: Staff can view inventory and create bills but cannot create or confirm purchases or cancel bills.
```