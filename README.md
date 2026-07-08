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