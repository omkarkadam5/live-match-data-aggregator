package com.fancode.aggregator.api;

import com.fancode.aggregator.api.ApiViews.CommentaryView;
import com.fancode.aggregator.api.ApiViews.MatchView;
import com.fancode.aggregator.api.ApiViews.ScoreView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/matches")
public class MatchController {

    private final MatchQueryService queries;

    public MatchController(MatchQueryService queries) {
        this.queries = queries;
    }

    @GetMapping
    public List<MatchView> list() {
        return queries.listMatches();
    }

    @GetMapping("/{matchId}")
    public MatchView get(@PathVariable String matchId) {
        return queries.getMatch(matchId);
    }

    @GetMapping("/{matchId}/score")
    public ScoreView score(@PathVariable String matchId) {
        return queries.getScore(matchId);
    }

    @GetMapping("/{matchId}/commentary")
    public CommentaryView commentary(@PathVariable String matchId) {
        return queries.getCommentary(matchId);
    }
}
