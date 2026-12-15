# Bari360

Rental-building app for Dhaka: landlords pin their building and get a Bari Code, tenants request to join, rent records and SMS reminders, plus a verified technician directory. Built by team SouthPawn for AppQuest 2.0.

## Stack
Java 17, Spring Boot 3, Maven, Thymeleaf + Bootstrap 5, Spring Data JPA, PostgreSQL (prod) / H2 (dev), Leaflet + OpenStreetMap, Applink (SMS, OTP, Subscription).

## Run locally
```bash
cp .env.example .env     # fill in values; never commit .env
./mvnw spring-boot:run   # dev profile (H2) is the default
```
Open http://localhost:8080 . H2 console: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:bari360`, user `sa`).

For production copy `src/main/resources/application-prod.yml.example` to `application-prod.yml` and set `SPRING_PROFILES_ACTIVE=prod`.

## AI tools used
- Claude Code (Anthropic)
- Google Antigravity
- Applink skill by hSenid Mobile
