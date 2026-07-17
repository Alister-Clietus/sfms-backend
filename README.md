# Scholarship and Financial Management System (SFMS)

Welcome to the SFMS project. This initiative operates across two primary repositories:
* **sfms-backend**: Spring Boot 3.x / Java 21 REST API.
* **sfms-frontend**: Angular 18+ SPA with Angular Material.

## Project Scope
This system is being developed strictly according to the approved 41-section System Requirements Specification (SRS).

## Getting Started
1. Install [ASDF](https://asdf-vm.com/) or [SDKMAN](https://sdkman.io/) + [NVM](https://github.com/nvm-sh/nvm).
2. Sync tools using the provided `.tool-versions` file (Java 21, Node 20.11.1).
3. Review the `TEAM_CHARTER.md` and `CONTRIBUTING.md` before picking up your first ticket.

## Definition of Done (DoD) - Section 35.10
* Code compiles cleanly and passes all static analysis (Spotless, Checkstyle, ESLint).
* Unit tests written and passing (Code coverage meets threshold).
* Integration tests written for critical paths.
* Swagger/OpenAPI documentation updated.
* PR reviewed and approved by at least 1 other developer.
* CI pipeline executes green.

# Identity and Access Management (IAM) Module

## Overview
The IAM module is responsible for authentication, session management, and role-based access control (RBAC). It strictly enforces a fail-closed security posture (SEC-005) and operates statelessly using HTTP-Only cookies.

## Authentication Architecture (Google OAuth 2.0 + PKCE)
Authentication is delegated to Google using the Authorization Code Flow with Proof Key for Code Exchange (PKCE) per **SRS Section 20.2**.

The following sequence diagram illustrates the end-to-end login flow implemented in this module:

```mermaid
sequenceDiagram
    autonumber
    participant U as User Browser
    participant A as Angular App (Frontend)
    participant S as Spring Boot (Backend)
    participant G as Google OAuth API

    U->>A: Clicks "Login with Google"
    A->>A: Generate PKCE (verifier + challenge)
    A->>A: Save state & verifier to SessionStorage
    A->>G: Redirect to Google /auth (with challenge & state)
    G-->>U: Prompts for Google Credentials
    U->>G: Authenticates & Consents
    G-->>A: Redirects to /oauth/callback?code=123&state=abc
    A->>A: Validate state match
    A->>S: POST /api/v1/auth/oauth/callback {code, verifier}
    
    rect rgb(240, 248, 255)
        Note over S,G: Server-Side Secure Token Exchange (SEC-007)
        S->>G: POST /token {client_id, secret, code, verifier}
        G-->>S: Returns {id_token, access_token}
    end
    
    S->>S: Verify Google ID Token Signature & Extract Email
    S->>S: Lookup User (or Auto-Provision as PENDING_ROLE_ASSIGNMENT)
    S->>S: Generate Application JWT (JTI, Roles, Expiry)
    S-->>A: Response 200 OK + Set-Cookie: SFMS_SESSION (HttpOnly)
    A->>A: Parse User Profile (Status, Roles)
    
    alt Status == PENDING_ROLE_ASSIGNMENT
        A->>U: Route to /pending-approval
    else Status == ACTIVE
        A->>U: Route to /dashboard
    end


# Payment Module

## Overview
The Payment module is responsible for tracking financial cycles, generating contributor obligations (BR-001), and eventually processing ledger transactions (Day 7+).

## Payment Cycle Resolution Logic (Section 13.5)
SFMS operates on dynamically configured financial years (Payment Cycles), rather than hardcoded calendar years. 

### Dependency on `CYCLE_START_MONTH_DAY`
To determine which cycle a given date belongs to, the `PaymentCycleResolver` queries the `ConfigurationService` for the time-versioned `CYCLE_START_MONTH_DAY` key.
* The value is stored as a `BigDecimal` representing `MM.DD`.
* For example, `10.01` means cycles run from October 1st of Year N to September 30th of Year N+1.

### Auto-Provisioning Mechanism
To eliminate manual administrative overhead, cycles are auto-provisioned "Just In Time" (JIT).
1. When a transaction or obligation generation requests a cycle for `Date X`.
2. The resolver checks `payment_cycles` where `start_date <= X <= end_date`.
3. If no cycle exists, it calculates the boundaries using the `CYCLE_START_MONTH_DAY` config and persists a new `PaymentCycle` record.
4. This transaction executes under `SERIALIZABLE` isolation to prevent race conditions when multiple concurrent requests attempt to generate the first boundary of a new year.

## Obligation Calculation (BR-001)
Contributor financial obligations are generated exactly once per cycle per contributor. The required amount is determined by querying the `CONTRIBUTION_RATE` configuration parameter, strictly evaluated **as of the `start_date` of the payment cycle**, not the current system date. This ensures retroactive audits always tie back to the correct historical policy.