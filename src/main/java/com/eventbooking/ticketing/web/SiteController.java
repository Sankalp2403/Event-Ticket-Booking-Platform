package com.eventbooking.ticketing.web;

import com.eventbooking.ticketing.dto.EventResponse;
import com.eventbooking.ticketing.dto.ShowResponse;
import com.eventbooking.ticketing.entity.Event;
import com.eventbooking.ticketing.exceptions.ResourceNotFoundException;
import com.eventbooking.ticketing.repository.EventRepository;
import com.eventbooking.ticketing.service.CatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Server-rendered event pages (so each event has its own title, description, canonical URL, social tags and
 * structured data in the first HTML a crawler sees), plus robots.txt, sitemap.xml and llms.txt.
 */
@RestController
@RequiredArgsConstructor
public class SiteController {

    private static final Pattern TOKEN = Pattern.compile("%[A-Z_]+%");
    private static final String OG_IMAGE = "/img/og-image.png";

    private final CatalogService catalogService;
    private final EventRepository eventRepository;

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrlRaw;

    private String base() {
        return SiteText.stripTrailingSlash(baseUrlRaw);
    }

    // ------------------------------------------------------------------ site pages (clean URLs)
    // The HTML files live in src/main/resources/pages (not in static/), so the only way to reach them is
    // through these routes. %BASE_URL% is filled in here, the same way sitemap.xml is generated.

    private ResponseEntity<String> page(String name) throws IOException {
        String html = SiteText.classpathText("pages/" + name + ".html").replace("%BASE_URL%", base());
        return ResponseEntity.ok().contentType(SiteText.HTML).body(html);
    }

    @GetMapping("/")
    public ResponseEntity<String> home() throws IOException {
        return page("index");
    }

    @GetMapping("/events")
    public ResponseEntity<String> events() throws IOException {
        return page("explore");
    }

    @GetMapping("/community")
    public ResponseEntity<String> community() throws IOException {
        return page("community");
    }

    @GetMapping("/login")
    public ResponseEntity<String> login() throws IOException {
        return page("login");
    }

    @GetMapping("/profile")
    public ResponseEntity<String> profile() throws IOException {
        return page("profile");
    }

    @GetMapping("/map")
    public ResponseEntity<String> map() throws IOException {
        return page("map");
    }

    @GetMapping("/bookings")
    public ResponseEntity<String> bookings() throws IOException {
        return page("bookings");
    }

    @GetMapping("/admin")
    public ResponseEntity<String> admin() throws IOException {
        return page("dashboard");
    }

    @GetMapping("/book/{showId:[0-9]+}")
    public ResponseEntity<String> seats(@PathVariable("showId") Long showId) throws IOException {
        return page("seating");
    }

    // ------------------------------------------------------------------ event page

    @GetMapping({"/events/{id:[0-9]+}", "/events/{id:[0-9]+}/{slug}"})
    public ResponseEntity<String> eventPage(@PathVariable("id") Long id,
                                            @PathVariable(value = "slug", required = false) String slug) throws IOException {
        EventResponse e;
        try {
            e = catalogService.getEvent(id);
        } catch (ResourceNotFoundException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(SiteText.HTML)
                    .body(SiteText.classpathText("static/error/404.html"));
        }

        String path = "/events/" + e.id() + "/" + SiteText.slug(e.title());
        String asked = "/events/" + id + (slug == null ? "" : "/" + slug);
        if (!path.equals(asked)) {
            return ResponseEntity.status(HttpStatus.MOVED_PERMANENTLY).header(HttpHeaders.LOCATION, path).build();
        }

        List<ShowResponse> upcoming = upcomingShows(id);

        String shortTitle = SiteText.shorten(e.title(), 42);
        String desc = SiteText.shorten(e.description(), 155);
        if (desc.isEmpty()) {
            desc = SiteText.shorten(e.title() + ": see show times and pick your exact seats.", 155);
        }

        StringBuilder meta = new StringBuilder();
        if (e.language() != null && !e.language().isBlank()) {
            meta.append("<span>").append(SiteText.html(e.language())).append("</span>");
        }
        if (e.durationMin() != null) {
            meta.append("<span>").append(e.durationMin()).append(" minutes</span>");
        }

        Map<String, String> v = new HashMap<>();
        v.put("%BASE_URL%", base());
        v.put("%PAGE_PATH%", path);
        v.put("%PAGE_TITLE%", SiteText.html(shortTitle + " tickets | Ticketing"));
        v.put("%PAGE_DESC%", SiteText.html(desc));
        v.put("%EVENT_TITLE%", SiteText.html(e.title()));
        v.put("%EVENT_DESC%", SiteText.html(e.description() == null ? "" : e.description()));
        v.put("%EVENT_CATEGORY%", SiteText.html(e.category() == null || e.category().isBlank() ? "Event" : e.category()));
        v.put("%EVENT_META%", meta.toString());
        v.put("%JSONLD%", jsonLd(e, path, desc, upcoming));

        return ResponseEntity.ok().contentType(SiteText.HTML).body(fill(SiteText.classpathText("seo/event.html"), v));
    }

    /** One pass over the template, so a value that happens to contain "%SOMETHING%" is never expanded again. */
    private static String fill(String template, Map<String, String> values) {
        Matcher m = TOKEN.matcher(template);
        StringBuilder out = new StringBuilder(template.length() + 1024);
        while (m.find()) {
            String val = values.get(m.group());
            m.appendReplacement(out, Matcher.quoteReplacement(val != null ? val : m.group()));
        }
        m.appendTail(out);
        return out.toString();
    }

    private List<ShowResponse> upcomingShows(Long eventId) {
        LocalDateTime now = LocalDateTime.now();
        return catalogService.showsForEvent(eventId).stream()
                .filter(s -> !"CANCELLED".equals(s.status()) && s.startTime() != null && s.startTime().isAfter(now))
                .sorted(Comparator.comparing(ShowResponse::startTime))
                .toList();
    }

    private String jsonLd(EventResponse e, String path, String desc, List<ShowResponse> upcoming) {
        String b = base();
        StringBuilder crumbs = new StringBuilder()
                .append("{\"@context\":\"https://schema.org\",\"@type\":\"BreadcrumbList\",\"itemListElement\":[")
                .append("{\"@type\":\"ListItem\",\"position\":1,\"name\":\"Home\",\"item\":").append(SiteText.json(b + "/")).append("},")
                .append("{\"@type\":\"ListItem\",\"position\":2,\"name\":\"Events\",\"item\":").append(SiteText.json(b + "/events")).append("},")
                .append("{\"@type\":\"ListItem\",\"position\":3,\"name\":").append(SiteText.json(e.title()))
                .append(",\"item\":").append(SiteText.json(b + path)).append("}]}");
        StringBuilder out = new StringBuilder("  <script type=\"application/ld+json\">").append(crumbs).append("</script>\n");

        if (!upcoming.isEmpty()) {
            ShowResponse first = upcoming.get(0);
            DateTimeFormatter f = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
            StringBuilder ev = new StringBuilder("{\"@context\":\"https://schema.org\",\"@type\":\"Event\"")
                    .append(",\"name\":").append(SiteText.json(e.title()))
                    .append(",\"description\":").append(SiteText.json(desc))
                    .append(",\"url\":").append(SiteText.json(b + path))
                    .append(",\"image\":[").append(SiteText.json(b + OG_IMAGE)).append("]")
                    .append(",\"startDate\":").append(SiteText.json(first.startTime().format(f)));
            if (e.durationMin() != null) {
                ev.append(",\"endDate\":").append(SiteText.json(first.startTime().plusMinutes(e.durationMin()).format(f)));
            }
            ev.append(",\"eventStatus\":\"https://schema.org/EventScheduled\"")
                    .append(",\"eventAttendanceMode\":\"https://schema.org/OfflineEventAttendanceMode\"")
                    .append(",\"location\":{\"@type\":\"Place\",\"name\":").append(SiteText.json(first.venueName()))
                    .append(",\"address\":{\"@type\":\"PostalAddress\",\"addressLocality\":").append(SiteText.json(first.city()))
                    .append("}}}");
            out.append("  <script type=\"application/ld+json\">").append(ev).append("</script>\n");
        }
        return out.toString();
    }

    // ------------------------------------------------------------------ robots, sitemap, llms

    @GetMapping(value = "/robots.txt", produces = "text/plain;charset=UTF-8")
    public String robots() {
        return "User-agent: *\n"
                + "Allow: /\n"
                + "Disallow: /api/\n"
                + "Disallow: /admin\n"
                + "Disallow: /bookings\n"
                + "Disallow: /login\n"
                + "Disallow: /profile\n"
                + "Disallow: /book/\n"
                + "\n"
                + "Sitemap: " + base() + "/sitemap.xml\n";
    }

    @GetMapping(value = "/sitemap.xml", produces = "application/xml;charset=UTF-8")
    public String sitemap() {
        String b = base();
        StringBuilder x = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        url(x, b + "/");
        url(x, b + "/events");
        url(x, b + "/community");
        url(x, b + "/map");
        for (Event e : eventRepository.findAll(PageRequest.of(0, 5000, Sort.by("id"))).getContent()) {
            url(x, b + "/events/" + e.getId() + "/" + SiteText.slug(e.getTitle()));
        }
        return x.append("</urlset>\n").toString();
    }

    private static void url(StringBuilder x, String loc) {
        x.append("  <url><loc>").append(SiteText.html(loc)).append("</loc></url>\n");
    }

    @GetMapping(value = "/llms.txt", produces = "text/plain;charset=UTF-8")
    public String llms() {
        String b = base();
        StringBuilder t = new StringBuilder()
                .append("# Ticketing\n\n")
                .append("> Ticketing is a web app for booking seats at live events. Visitors browse events, open a show, ")
                .append("choose exact seats on a live seat map (up to six), hold them for ten minutes and pay to confirm. ")
                .append("Unpaid holds are released automatically.\n\n")
                .append("## Pages\n\n")
                .append("- [Home](").append(b).append("/): overview and the latest events\n")
                .append("- [Explore events](").append(b).append("/events): search by title, filter by category and language\n")
                .append("- [Community](").append(b).append("/community): community-hosted events with RSVP, and squads that people join to go together, with a squad chat\n\n")
                .append("## Events\n\n");
        for (Event e : eventRepository.findAll(PageRequest.of(0, 100, Sort.by("id"))).getContent()) {
            t.append("- [").append(e.getTitle().replace("]", ")")).append("](")
                    .append(b).append("/events/").append(e.getId()).append('/').append(SiteText.slug(e.getTitle())).append(")");
            if (e.getCategory() != null && !e.getCategory().isBlank()) {
                t.append(": ").append(e.getCategory());
            }
            t.append('\n');
        }
        return t.toString();
    }
}
