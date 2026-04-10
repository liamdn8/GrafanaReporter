# GrafanaReporter

Grafana Reporter is a Java + React application for generating checklist-based HTML/PDF reports from Grafana dashboards and panels.

## Project Structure

- `backend/`: Spring Boot backend API
- `frontend/`: React + TypeScript frontend
- `docker-compose.yml`: local PostgreSQL development stack

## Local Development

### Backend
```bash
cd backend
mvn spring-boot:run
```

### Frontend
```bash
cd frontend
npm install
npm run dev
```

### Database
```bash
docker compose up -d postgres
```
