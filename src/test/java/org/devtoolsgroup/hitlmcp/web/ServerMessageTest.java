/*
MIT License

Copyright (c) 2026-present DevToolsGroup (https://github.com/DevToolsGroup)

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
*/

package org.devtoolsgroup.hitlmcp.web;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import org.devtoolsgroup.hitlmcp.review.Phase;
import org.devtoolsgroup.hitlmcp.review.ReviewView;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ServerMessageTest {

    private static final ReviewView VIEW = new ReviewView("r1", "sql", "{}", Instant.parse("2026-11-18T10:00:00Z"),
            Phase.AWAITING_RESULT_APPROVAL, "out", true);
    private static final String VIEW_JSON = """
            {"id":"r1","tool":"sql","input":"{}","startedAt":"2026-11-18T10:00:00Z",\
            "phase":"AWAITING_RESULT_APPROVAL","output":"out","outputError":true}""";

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private String write(ServerMessage message) {
        return jsonMapper.writerFor(ServerMessage.class).writeValueAsString(message);
    }

    @Test
    void snapshot() {
        assertThat(write(new ServerMessage.Snapshot(10, 20, List.of(VIEW))))
                .isEqualTo("{\"type\":\"snapshot\",\"pageSize\":10,\"maxMessageChars\":20,\"reviews\":["
                        + VIEW_JSON + "]}");
    }

    @Test
    void upsert() {
        assertThat(write(new ServerMessage.Upsert(VIEW)))
                .isEqualTo("{\"type\":\"upsert\",\"review\":" + VIEW_JSON + "}");
    }

    @Test
    void remove() {
        assertThat(write(new ServerMessage.Remove("r1"))).isEqualTo("{\"type\":\"remove\",\"id\":\"r1\"}");
    }

    /** Without a name Jackson would write the class name as the type, which the page does not know. */
    @Test
    void everyMessageHasATypeName() {
        JsonSubTypes.Type[] types = ServerMessage.class.getAnnotation(JsonSubTypes.class).value();

        assertThat(Arrays.stream(types).map(JsonSubTypes.Type::value))
                .containsExactlyInAnyOrder(ServerMessage.class.getPermittedSubclasses());
    }
}
