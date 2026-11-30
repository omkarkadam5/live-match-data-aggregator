package com.fancode.mock.providerb.api;

import com.fancode.mock.providerb.script.MatchClock;
import com.fancode.mock.providerb.script.MatchTimeline;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/** Not part of the provider's API: lets a person or a test step through the script deterministically. */
@RestController
@RequestMapping("/control")
public class ControlController {

    public record StepInfo(int step, String name, String kind) {
    }

    public record ControlState(int currentStep, int totalSteps, StepInfo current, List<StepInfo> steps) {
    }

    private final MatchClock clock;

    public ControlController(MatchClock clock) {
        this.clock = clock;
    }

    @GetMapping
    public ControlState state() {
        MatchTimeline timeline = clock.timeline();
        List<StepInfo> steps = IntStream.range(0, timeline.size()).mapToObj(this::info).toList();
        return new ControlState(clock.currentStep(), timeline.size(), info(clock.currentStep()), steps);
    }

    @PostMapping("/advance")
    public StepInfo advance() {
        return info(clock.advance());
    }

    @PostMapping("/reset")
    public StepInfo reset() {
        return info(clock.jumpTo(0));
    }

    @PostMapping("/steps/{step}")
    public StepInfo jump(@PathVariable int step) {
        return info(clock.jumpTo(step));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> badStep(IllegalArgumentException e) {
        return Map.of("error", e.getMessage());
    }

    private StepInfo info(int step) {
        MatchTimeline.StepResponse r = clock.timeline().at(step);
        String kind = r instanceof MatchTimeline.Failure f ? "error " + f.httpStatus() : "ok";
        return new StepInfo(step, r.name(), kind);
    }
}
