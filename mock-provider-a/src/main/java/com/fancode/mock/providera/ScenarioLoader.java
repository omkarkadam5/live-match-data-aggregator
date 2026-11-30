package com.fancode.mock.providera;

import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

@Component
public class ScenarioLoader {

    private final ResourceLoader resources;
    private final JsonMapper json;

    public ScenarioLoader(ResourceLoader resources, JsonMapper json) {
        this.resources = resources;
        this.json = json;
    }

    /**
     * @param scenario a built-in name ("match", "worked-example"), a path ending in .json,
     *                 or a Spring resource location (classpath:..., file:...)
     */
    public Scenario load(String scenario) {
        Resource resource = resources.getResource(location(scenario));
        try (InputStream in = resource.getInputStream()) {
            return json.readValue(in, Scenario.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read scenario '" + scenario + "' from " + resource, e);
        }
    }

    static String location(String scenario) {
        if (scenario.startsWith("classpath:") || scenario.startsWith("file:")) {
            return scenario;
        }
        if (scenario.endsWith(".json")) {
            return "file:" + scenario;
        }
        return "classpath:scenarios/" + scenario + ".json";
    }
}
