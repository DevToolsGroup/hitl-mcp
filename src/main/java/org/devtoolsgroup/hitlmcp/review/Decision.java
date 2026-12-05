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

package org.devtoolsgroup.hitlmcp.review;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * The user's answer to a review. Each type answers one phase:
 * an {@link InputDecision} answers an {@link InputReview}, an {@link OutputDecision} answers an {@link OutputReview}.
 * <p>
 * The browser sends a decision as JSON; its {@code phase} property, the phase the user was shown, selects the type.
 * The type names must match the {@link Phase} names.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "phase")
@JsonSubTypes({
        @JsonSubTypes.Type(value = InputDecision.class, name = "AWAITING_CALL_APPROVAL"),
        @JsonSubTypes.Type(value = OutputDecision.class, name = "AWAITING_RESULT_APPROVAL"),
})
public sealed interface Decision permits InputDecision, OutputDecision {

    /** The id of the review this decision answers. */
    String id();

    /** A copy of this decision answering the review with the given id. */
    Decision withId(String id);
}
