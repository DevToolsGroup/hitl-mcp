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
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import org.devtoolsgroup.hitlmcp.review.ReviewView;

import java.util.List;

/**
 * A message from the server to the review page; these are all of them.
 * Its {@code type} property names the message. See the "WebSocket protocol" section of doc/mcp-design.md.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = ServerMessage.Snapshot.class, name = "snapshot"),
        @JsonSubTypes.Type(value = ServerMessage.Upsert.class, name = "upsert"),
        @JsonSubTypes.Type(value = ServerMessage.Remove.class, name = "remove"),
})
public sealed interface ServerMessage {

    /**
     * Sent on connect, so a page refresh or a late connection loses nothing.
     *
     * @param pageSize        how many characters of an input or output are shown on one page of a card
     * @param maxMessageChars the longest message the page may send, JSON-encoded
     * @param reviews         all pending reviews, oldest first
     */
    record Snapshot(int pageSize, int maxMessageChars, List<ReviewView> reviews) implements ServerMessage {
    }

    /** A review was created or changed its phase. */
    record Upsert(ReviewView review) implements ServerMessage {
    }

    /** A review is finished. */
    record Remove(String id) implements ServerMessage {
    }
}
