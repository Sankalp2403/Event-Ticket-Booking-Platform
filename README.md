# Ticketing

An event-ticketing website with seat booking, a community hub (events, RSVPs, squads), an event map, recommendations
and basic safety tools. Spring Boot 4, Java 25, MySQL 8, plain HTML/CSS/JS pages (no build step).

## What it does

| Area | Features |
|---|---|
| **Booking** | Seat map per show, hold seats for 10 minutes, confirm with payment, cancel with refund, expiry job frees stale holds. Seat updates are atomic, so two people can never get the same seat. |
| **Accounts** | Register and log in (JWT). A profile page collects phone, age, city, an "About me" and interests. |
| **Community events** | Anyone can propose an event. Admins approve or reject it (the organizer is notified). RSVPs are atomic and respect capacity. |
| **Squads** | Group up for an event: ask to join, host accepts or declines, members-only chat, roster with bios, leave squad, and a "Sit together" button on the seat page that suggests seats side by side. |
| **Map** | `/map` shows ticketed shows and community events inside a radius you choose (Leaflet + OpenStreetMap). |
| **Recommendations** | "Recommended for you" on Explore and Map, based on events you attended and your interests. |
| **Safety** | Reports (events, squads, people), blocking, rate limits, and a notification bell. |
| **Admin** | Create venues (with map coordinates), events and shows, an occupancy and revenue report, and the reports queue. |
| **Themes** | Light, Dark and Coffee, each built on a 70 / 20 / 10 colour split (base / second colour / accent). |

## Run it

You need **JDK 25**, **Maven** (or the included `mvnw`) and **MySQL 8**.

1. Create the databases:
   ```sql
   CREATE DATABASE event_booking;
   CREATE DATABASE event_booking_test;   -- used only by the automated tests
   ```
2. Open `src/main/resources/application.properties` and set `spring.datasource.username`, `spring.datasource.password`
   and a long random `jwt.secret`. Hibernate creates and updates the tables on start (`ddl-auto=update`).
3. Start the app:
   ```bash
   ./mvnw spring-boot:run
   ```
   Open <http://localhost:8080>.
4. Optional demo data (run in MySQL after the first start):
   * `community_dummy_data.sql` adds users, community events, RSVPs, squads and chat. Every demo login uses the password
     `Password@123` (admin: `admin@seed.example`). Safe to run again.
   * `venue_demo_coordinates.sql` gives venues demo coordinates so ticketed shows appear on the map.

To make someone an admin, set `role = 'ADMIN'` on their row in `users`.

### Settings that matter

| Property | Meaning |
|---|---|
| `app.base-url` | Public address, used in SEO tags and the sitemap. Set `APP_BASE_URL` in production. |
| `app.rate-limit.enabled` | `true` by default. Turns the in-memory rate limits on or off. |
| `app.scheduling.enabled` | Turns the background hold-expiry job on or off (the tests switch it off). |

## Tests

```bash
./mvnw test
```

The database tests run on **`event_booking_test`** and **delete every row** there before each test. They refuse to run if
the datasource URL does not contain `event_booking_test`, so they cannot touch the development data.

| Test | What it proves |
|---|---|
| `SeatHoldConcurrencyTest` | Many threads fight for the same seats: exactly one wins each seat. Expiry, confirm and cancel are consistent. |
| `RsvpConcurrencyTest` | 20 threads fight for 5 spots: exactly 5 get in, the counter matches the rows. One person clicking 10 times counts once. |
| `SquadConcurrencyTest` | A squad of 3 accepts exactly 2 of 10 simultaneous requests. Accepting twice counts once. Five "Leave" clicks free one place. |
| `SecurityMockMvcTest` | The HTTP contract: **401** without login, **403** for non-admins, non-hosts and private locations, **409** for duplicate RSVP, full event, duplicate join, full squad and duplicate report, **429** for chat spam. |
| `BookingIntegrationTest` | Booking endpoints reject missing logins. |
| `SeatMatchingServiceTest`, `RateLimiterTest`, `RefundCalculatorTest` | Plain unit tests with no database. |

## Rules worth knowing

* **Who decides a race:** the database. Counters are updated with conditional SQL (`UPDATE ... WHERE count < max`), and status
  changes are gated the same way, so two clicks at once can only succeed once.
* **Location privacy:** community events show a place name publicly. On the map their position is blurred to about 1 km and
  distances are measured to the blurred spot. The exact coordinates (`GET /api/v1/community/events/{id}/location`) go only to
  the organizer, admins and people whose RSVP is **GOING**; everyone else gets 403.
* **Profile privacy:** squads see your name, bio and interests. Phone, age and emergency contact are never shared.
* **Blocking:** a blocked person cannot join your squads (and you cannot join theirs), pending requests from them are declined,
  and their chat messages are hidden from you.
* **Rate limits (per user, in memory):** chat 12 per 30 s, join requests 10 per minute, RSVPs 20 per minute, reports 5 per hour,
  login attempts 10 per minute per email. Over the limit returns **429**. The counters live in one server's memory; with several
  servers move them to a shared store such as Redis.
* **Recommendations:** events you attended count most, then your profile interests, then events that are soon or nearby. Events
  you already have a ticket or RSVP for are left out.

## API reference

All paths start with `/api/v1`. "Login" means `Authorization: Bearer <token>`. Errors come back as JSON with a status and message.

**Public**

| Method and path | Purpose |
|---|---|
| `POST /auth/register`, `POST /auth/login` | Create an account / get a token |
| `GET /public/events`, `/public/events/{id}`, `/public/events/{id}/shows`, `/public/shows/{id}/seats` | Catalogue and seat map (`q` matches title, venue name or city) |
| `GET /public/map/events?lat&lng&radiusKm&category&community` | Events inside a radius (blurred community positions) |
| `GET /public/community/events`, `/public/community/events/nearby`, `/public/community/squads` | Community listings |

**Signed-in users**

| Method and path | Purpose |
|---|---|
| `GET/PUT /profile` | Own profile |
| `GET /recommendations?lat&lng` | Suggestions from past events and interests |
| `POST /bookings/hold`, `POST /bookings/{id}/confirm`, `POST /bookings/{id}/cancel`, `GET /bookings/me` | Booking |
| `POST /community/events`, `GET /community/rsvps/mine` | Propose a community event / my RSVPs |
| `POST /community/squads`, `GET /community/squads/mine`, `GET /community/squads/{id}` | Create a squad, my squads, squad detail with roster |
| `POST/DELETE /community/events/{id}/rsvp` | RSVP or cancel |
| `GET /community/events/{id}/location` | Exact spot (organizer, admin, GOING guests only) |
| `POST /squads/{id}/join`, `/members/{uid}/accept`, `/members/{uid}/decline`, `/leave` | Squad membership |
| `GET /squads/{id}/seat-suggestion?showId=` | Seats for the whole squad, side by side when possible |
| `GET/POST /squads/{id}/messages` | Members-only chat |
| `GET /notifications`, `POST /notifications/{id}/read`, `POST /notifications/read-all` | The bell |
| `POST /reports` | Report an `EVENT`, `SQUAD` or `USER` (reasons: SPAM, HARASSMENT, UNSAFE, FAKE, OTHER) |
| `GET /blocks`, `POST/DELETE /blocks/{userId}` | Block list |

**Admin only**

| Method and path | Purpose |
|---|---|
| `POST /admin/venues`, `/admin/events`, `/admin/shows` | Catalogue management (shows get their seats generated) |
| `GET /admin/community/events/pending`, `POST /admin/community/events/{id}/approve`, `/reject` | Decide on proposed community events (`reject` takes an optional `reason`) |
| `GET /admin/occupancy` | Booked / held / free seats, occupancy % and revenue per show, plus totals |
| `GET /admin/reports?status=OPEN`, `POST /admin/reports/{id}/resolve` | Moderation queue |

## Pages

`/` home · `/events` explore (filters: category, language, time slot, venue search) · `/events/{id}/{slug}` event ·
`/book/{showId}` seat map · `/bookings` my bookings · `/community` events and squads · `/map` event map ·
`/profile` profile · `/login` · `/admin` dashboard.

## Project layout

```
src/main/java/com/eventbooking/ticketing/
  controller/   REST endpoints         service/     business rules
  repository/   Spring Data queries    entity/      JPA entities
  dto/          request/response types enums/       status and type enums
  exceptions/   ApiException + handler web/         HTML pages, sitemap, robots
src/main/resources/pages/   HTML pages     static/js, static/css   browser code and styles
src/test/java/              concurrency, integration, unit and support classes
```

## Known limits

* Payments are simulated. There is no real payment gateway.
* Notifications appear in the bell (checked every minute); there is no email or push yet.
* Map tiles come from OpenStreetMap's public servers, which is fine for demos and low traffic. Use a tile provider for production.
* Rate limits are per server (see above).
