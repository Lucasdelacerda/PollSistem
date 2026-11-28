# Polls 📊

A Spring Boot REST API for creating polls, collecting votes, and tracking results in real time.

## ✨ Features

- Create users and polls with multiple options.
- Register and authenticate users with BCrypt-hashed passwords and signed JWT access tokens.
- Use the React frontend for login, registration, profiles, poll creation, voting, and results.
- Allow poll creators to edit titles, questions, and options or delete their polls.
- Start every new poll in the `OPEN` state.
- Finish polls manually or automatically when `finishDate` is reached.
- Allow one vote per user for each poll.
- Validate that a selected option belongs to the poll being voted on.
- Update option vote counts in the same transaction as the vote.
- Return a descending ranking, percentages, total votes, and all tied winners.
- Stream result updates to connected clients with Server-Sent Events (SSE).

## 🧰 Technology

- Java 25
- Spring Boot 4.2.0-M2
- Spring MVC, Spring Data JPA, and Jakarta Bean Validation
- MySQL 8.4
- Docker Compose
- Maven Wrapper
- React 19 and React Router
- Tailwind CSS 4
- Vite

## 🚀 Getting started

### Requirements

- JDK 25
- Node.js 20 or newer
- Docker Desktop with Docker Compose
- No separate Maven installation is needed; use the included wrapper.

### Run the application with Docker

Copy the example environment file, then build and start the API and MySQL:

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
docker compose up --build -d
```

Before starting, set `JWT_SECRET` in `.env` to a random value of at least 32 bytes. Generate one with `openssl rand -hex 32`; the Compose configuration refuses to start the API when this variable is missing.

On macOS or Linux:

```bash
test -f .env || cp .env.example .env
docker compose up --build -d
```

Set `JWT_SECRET` in `.env` to a random value of at least 32 bytes before starting (you can generate one with `openssl rand -hex 32`).

The API is available at `http://localhost:8080`. MySQL is exposed on host port `3308` by default (change `MYSQL_PORT` in `.env` if needed), and its data is persisted in the `mysql-data` Docker volume. The credentials in `.env.example` are for local development only; change them before exposing the services to other users or networks.

To run the application directly with Maven instead, start MySQL with `docker compose up -d mysql`, set `JWT_SECRET` in the terminal, then run `.\mvnw.cmd spring-boot:run` on Windows or `./mvnw spring-boot:run` on macOS/Linux. PowerShell example: `$env:JWT_SECRET = "<random value from openssl rand -hex 32>"`.

Stop the application and database with `docker compose down`.

### Run the React frontend

In a second terminal, install the frontend dependencies and start Vite:

```powershell
cd frontend
npm install
npm run dev
```

The frontend is available at `http://localhost:5173`. It expects the API at `http://localhost:8080` by default.

To use a different API address, copy the example environment file before starting Vite:

```powershell
cd frontend
Copy-Item .env.example .env
```

Then set `VITE_API_URL` in `frontend/.env` if necessary.

### Run everything locally

Open two terminals in the repository root.

#### Terminal 1 — start the API and MySQL

```powershell
docker compose up --build -d
```

Wait until MySQL and the API are running. The API will be available at `http://localhost:8080`.

#### Terminal 2 — start the React frontend

```powershell
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173` in the browser.

Useful commands:

```powershell
docker compose logs -f app
docker compose ps
docker compose down
```

Use `docker compose logs -f app` to follow the API logs, `docker compose ps` to check the services, and `docker compose down` to stop MySQL and the API.

## 🗺️ API

The examples below use `http://localhost:8080` as the base URL. Dates use ISO local date-time format (`yyyy-MM-dd'T'HH:mm:ss`) and do not include a timezone.

### Authentication

Registration and login return a user profile and a signed JWT. The token is valid for one hour. Send it as a Bearer token when creating polls, voting, finishing/cancelling polls, or deleting a poll. Poll lists, details, results, and SSE streams remain public.

```http
Authorization: Bearer <token>
```

The JWT signing key is supplied through `JWT_SECRET` and must contain at least 32 bytes. For Docker Compose, add a strong random value to the root `.env` file (generate one with `openssl rand -hex 32`). For a direct Maven run, set the same environment variable in the terminal before starting Spring Boot. Do not use a committed or predictable key in a deployed environment.

### Users

#### Create a user

```http
POST /users
Content-Type: application/json
```

```json
{
  "name": "Alex Morgan",
  "email": "alex@example.com",
  "password": "secret123"
}
```

#### Login

```http
POST /users/login
Content-Type: application/json
```

```json
{
  "email": "alex@example.com",
  "password": "secret123"
}
```

Registration and login respond with this shape:

```json
{
  "token": "<signed-jwt>",
  "user": {
    "id": 1,
    "name": "Alex Morgan",
    "email": "alex@example.com"
  }
}
```

### Polls

#### Create a poll

The authenticated user becomes the creator. Options are created atomically with the poll.

```http
POST /poll
Authorization: Bearer <token>
Content-Type: application/json
```

```json
{
  "title": "Team lunch",
  "question": "Where should we go?",
  "finishDate": "2026-11-18T21:00:00",
  "options": [
    "Italian",
    "Japanese",
    "Mexican"
  ]
}
```

Polls require at least two non-empty options and a future `finishDate`.

#### List polls

```http
GET /polls
```

#### Get poll details

```http
GET /poll/{pollId}
```

The response includes the poll status, creator ID, dates, and options with their current vote counts.

#### Edit a poll

Only the creator can edit an open poll. Include the option IDs for options to keep; omit an ID to add an option, and omit an existing option from the list to remove it. Editing or removing an option deletes its existing votes; unchanged options keep their votes. Users whose votes were deleted may vote again.

```http
PUT /poll/{pollId}
Authorization: Bearer <token>
Content-Type: application/json
```

```json
{
  "title": "Team lunch",
  "question": "Where should we go?",
  "options": [
    { "id": 2, "text": "Japanese" },
    { "id": 3, "text": "Mexican" },
    { "text": "Thai" }
  ]
}
```

At least two non-empty options are required. The option with ID `2` keeps its votes if its text is unchanged; changing its text resets its votes to zero.

### Votes and results

#### Vote

```http
POST /polls/{pollId}/vote
Authorization: Bearer <token>
Content-Type: application/json
```

```json
{
  "optionId": 2
}
```

The response contains the updated poll results. The authenticated user may vote only once per poll. The API rejects votes for closed or expired polls and options that do not belong to the requested poll.

#### Get results

```http
GET /polls/{pollId}/results
```

Example response:

```json
{
  "pollId": 7,
  "title": "Team lunch",
  "status": "OPEN",
  "totalVotes": 4,
  "ranking": [
    {
      "optionId": 2,
      "text": "Japanese",
      "votes": 3,
      "percentage": 75.00,
      "rank": 1
    },
    {
      "optionId": 1,
      "text": "Italian",
      "votes": 1,
      "percentage": 25.00,
      "rank": 2
    }
  ],
  "winners": [
    {
      "optionId": 2,
      "text": "Japanese",
      "votes": 3,
      "percentage": 75.00,
      "rank": 1
    }
  ]
}
```

Ranking is sorted from most votes to fewest. Tied options share a rank and are all included in `winners`. When there are no votes, `winners` is empty.

#### Subscribe to live results

Use the same results URL with the `text/event-stream` media type. Browser `EventSource` sends this `Accept` header automatically.

```javascript
const source = new EventSource("/polls/7/results");

source.addEventListener("results", (event) => {
  const results = JSON.parse(event.data);
  console.log(results.totalVotes, results.ranking);
});
```

Subscribers receive the current results when they connect and an updated `results` event after each committed vote.

### Poll lifecycle

#### Finish a poll

Only the poll creator can finish it.

```http
PATCH /polls/{pollId}/finish
Authorization: Bearer <token>
```

The user ID is taken from the token, not from a query parameter.

#### Cancel a poll

Only the poll creator can cancel an open poll.

```http
PATCH /polls/{pollId}/cancel
Authorization: Bearer <token>
```

The user ID is taken from the token, not from a query parameter.

Expired polls are closed by a background task within one minute and are also marked closed when accessed. Votes are rejected as soon as the finish time has passed.

#### Delete a poll

Only the poll creator can delete it. Its options and votes are removed with it.

```http
DELETE /poll/{pollId}
Authorization: Bearer <token>
```

The user ID is taken from the token, not from a query parameter.

## 🗃️ Data model

```mermaid
erDiagram
    USER ||--o{ POLL : creates
    USER ||--o{ VOTE : casts
    POLL ||--o{ POLL_OPTION : contains
    POLL ||--o{ VOTE : receives
    POLL_OPTION ||--o{ VOTE : selected_in
```

The database enforces a unique `(poll_id, user_id)` pair in `votes`, preventing a user from voting twice in the same poll, including concurrent requests.

## 🧪 Tests

The integration tests exercise the HTTP endpoints against a disposable MySQL test service. Start it, run the full JUnit suite, and stop the test service:

```powershell
docker compose --profile test up -d --wait mysql-test
.\mvnw.cmd test
docker compose --profile test stop mysql-test
```

On macOS or Linux, replace `.\mvnw.cmd` with `./mvnw`. The suite covers registration and login with JWT issuance, unauthorized and invalid-token requests, poll creation/listing/details, creator-only editing and deletion, vote resets for changed options, voting and duplicate-vote rules, JSON results and ranking, the SSE route, and finishing/cancelling polls. It also includes focused service tests.

## 🔐 Security

Spring Security is configured as a stateless API using JWT Bearer authentication. Registration and login are public; poll reads and results are also public. Poll creation and voting require a valid token. Only the creator can edit, finish/cancel, or delete a poll. The API derives the acting user from the token and checks poll ownership for owner-only operations, rather than trusting a client-supplied `userId`.

Passwords are hashed with BCrypt. JWTs are signed with the `JWT_SECRET` environment variable and expire after one hour. Use a unique, randomly generated secret outside local development. The browser stores the access token in local storage, so this learning project should not be considered production-ready without a broader deployment and browser-storage security review.

## 📁 Project structure

```text
src/main/java/com/scrimet/polls/
├── polls/       # Poll endpoints, lifecycle, and result calculations
├── polloptions/ # Poll option entity, repository, and service
├── users/       # User registration and persistence
└── votes/       # Vote entity, validation, and vote persistence
```
