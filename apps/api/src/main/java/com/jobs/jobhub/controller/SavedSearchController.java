package com.jobs.jobhub.controller;

import com.jobs.jobhub.listing.SavedSearch;
import com.jobs.jobhub.repository.SavedSearchRepository;
import com.jobs.jobhub.repository.UserRepository;
import com.jobs.jobhub.service.PublicIds;
import com.jobs.jobhub.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/saved-searches")
public class SavedSearchController {
    private static final int MAX = 10;

    private final SavedSearchRepository searches;
    private final UserRepository users;
    private final PublicIds ids;

    public SavedSearchController(SavedSearchRepository searches, UserRepository users, PublicIds ids) {
        this.searches = searches;
        this.users = users;
        this.ids = ids;
    }

    public record Form(@NotNull @Size(max=100) @Pattern(regexp=UserService.NO_NUL) String words,
                       @NotNull @Size(max=100) @Pattern(regexp=UserService.NO_NUL) String source,
                       boolean egyptOnly, @Min(0) @Max(1000) int minPay, @NotNull @Pattern(regexp="|ongoing|once") String kind) {}
    public record Search(String id, String words, String source, boolean egyptOnly, int minPay, String kind, Instant seenAt) {}

    @GetMapping
    public List<Search> list(@AuthenticationPrincipal Jwt jwt) {
        return searches.findByUserIdOrderById(user(jwt)).stream().map(this::view).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Search add(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Form form) {
        int user = user(jwt);
        // The lock keeps two clicks at once from passing the limit, and stops an account that is being deleted.
        users.lock(user).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var own = searches.findByUserIdOrderById(user);
        var same = own.stream().filter(search -> search.getWords().equalsIgnoreCase(form.words().strip())
                && search.getSource().equals(form.source()) && search.isEgyptOnly() == form.egyptOnly()
                && search.getMinPay() == form.minPay() && search.getKind().equals(form.kind())).findFirst();
        if (same.isPresent()) return view(same.get());
        if (own.size() >= MAX) throw new ResponseStatusException(HttpStatus.CONFLICT, "Too many saved searches");
        return view(searches.save(new SavedSearch(user, form.words().strip(), form.source(), form.egyptOnly(),
                form.minPay(), form.kind(), Instant.now())));
    }

    @PutMapping("/{id}/seen")
    @Transactional
    public Search seen(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        var search = own(jwt, id);
        search.seen(Instant.now());
        return view(search);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        searches.delete(own(jwt, id));
    }

    private SavedSearch own(Jwt jwt, String id) {
        return searches.findByIdAndUserId(ids.read(PublicIds.Kind.SEARCH, id), user(jwt)).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static int user(Jwt jwt) {
        return Integer.parseInt(jwt.getSubject());
    }

    private Search view(SavedSearch search) {
        return new Search(ids.of(PublicIds.Kind.SEARCH, search.getId()), search.getWords(), search.getSource(), search.isEgyptOnly(), search.getMinPay(),
                search.getKind(), search.getSeenAt());
    }
}
