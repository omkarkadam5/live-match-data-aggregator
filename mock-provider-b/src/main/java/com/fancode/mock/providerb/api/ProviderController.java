package com.fancode.mock.providerb.api;

import com.fancode.mock.providerb.script.MatchClock;
import com.fancode.mock.providerb.script.MatchTimeline;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.function.Function;

/** Provider B's public polling API. */
@RestController
@RequestMapping("/provider/matches/{id}")
public class ProviderController {

    private final MatchClock clock;

    public ProviderController(MatchClock clock) {
        this.clock = clock;
    }

    @GetMapping("/score")
    public ResponseEntity<?> score(@PathVariable String id) {
        return respond(id, MatchTimeline.Ok::score);
    }

    @GetMapping("/commentary")
    public ResponseEntity<?> commentary(@PathVariable String id) {
        return respond(id, MatchTimeline.Ok::commentary);
    }

    private ResponseEntity<?> respond(String id, Function<MatchTimeline.Ok, Object> body) {
        if (!clock.timeline().providerMatchId().equals(id)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "unknown match " + id));
        }
        return switch (clock.currentResponse()) {
            case MatchTimeline.Ok ok -> ResponseEntity.ok(body.apply(ok));
            case MatchTimeline.Failure failure -> ResponseEntity.status(failure.httpStatus())
                    .body(Map.of("error", "temporarily unavailable"));
        };
    }
}
