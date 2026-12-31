# Ticket SaaS (Jira Clone)

A Jira-style project management app. Teams can create projects, track issues on a Kanban board, and work together in real time.

- **Live demo:**  https://ticket-saas-internship.vercel.app
- **Backend API:** https://ticket-saas-internship.onrender.com
- **Demo video:** https://drive.google.com/file/d/12supDHnGv22qONrWlDCm0U0Sr5ztDG2t/view

## Features

- **Issues and subtasks:** create issues and subtasks, with a rule that a parent cannot be Done while subtasks are open
- **Dependencies:** mark an issue as blocked by another issue, with protection against circular dependencies
- **Time tracking:** log work on issues, see issue and sprint totals, edit or delete entries (assignee or project owner only), with an audit history
- **Secure login:** JWT authentication, user profile, protected API
- **Real-time updates:** see who else is viewing an issue, a "typing..." indicator, and live changes to comments, status, blockers and time logs (WebSocket)
- **Notifications:** in-app bell with unread count, plus email, for new assignee, status change, new comment, new attachment, and when a blocking issue is Done
- **File attachments:** upload, download and delete files on an issue (PNG, JPG, GIF, PDF, TXT, up to 5 MB), stored in MongoDB GridFS

## Tech stack

| Part | Technology |
|---|---|
| Backend | Java 17, Spring Boot, Spring Data MongoDB, WebSocket |
| Database | MongoDB Atlas (GridFS for files) |
| Frontend | Next.js, React, TypeScript, Tailwind CSS |
| Auth | JWT |
| Deployment | Render (backend, Docker), Vercel (frontend) |

## Project structure

```
client/   Next.js frontend
server/   Spring Boot backend (with Dockerfile)
```

## Run locally

### 1. Backend

Requirements: Java 17 and a MongoDB database (Atlas or local).

Set these environment variables, then start the server:

| Variable | Description |
|---|---|
| `SPRING_DATA_MONGODB_URI` | MongoDB connection string |
| `JWT_SECRET` | Long random secret used to sign login tokens |
| `MAIL_USERNAME` | Email account used to send notifications (optional) |
| `MAIL_PASSWORD` | App password for that email account (optional) |
| `MAIL_LOG_LINKS` | Set to `true` to print emails in the console instead of sending them |
| `CORS_ORIGINS` | Allowed frontend URLs, default `http://localhost:3000` |
| `FRONTEND_URL` | Frontend URL used in emails, default `http://localhost:3000` |
| `BACKEND_URL` | Backend URL, default `http://localhost:8080` |

```bash
cd server
./mvnw spring-boot:run
```

The API runs on http://localhost:8080.

### 2. Frontend

```bash
cd client
npm install
npm run dev
```

Open http://localhost:3000. The frontend calls the backend at `API_BASE_URL` (default `http://localhost:8080`).

## Deployment

- **Backend:** Docker image built from `server/Dockerfile`, deployed on Render. Settings are read from environment variables (listed above) and the port from `PORT`.
- **Frontend:** deployed on Vercel with `API_BASE_URL` pointing to the Render backend.
- On the free Render plan the server sleeps after inactivity, so the first request may take up to a minute.

## Testing with two users

Real-time updates, typing indicator and notifications need two accounts at the same time. Use two different browsers (or one normal window and one Incognito window), because tabs of the same browser share one login.