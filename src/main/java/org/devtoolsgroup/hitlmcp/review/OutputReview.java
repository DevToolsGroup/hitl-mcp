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

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;

/**
 * The result of an approved tool invocation, which the user decides on. The last phase of a review.
 * Everything known before the result is taken from the {@link ExecutingReview} this review was created from.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class OutputReview implements Review {

    @Getter
    private final ExecutingReview executingReview;
    @Getter
    private final String output;
    @Getter
    private final boolean outputError;

    private final CompletableFuture<OutputDecision> decision = new CompletableFuture<>();

    @Override
    public String getId() {
        return executingReview.getId();
    }

    @Override
    public String getTool() {
        return executingReview.getTool();
    }

    @Override
    public String getInput() {
        return executingReview.getInput();
    }

    @Override
    public Instant getStartedAt() {
        return executingReview.getStartedAt();
    }

    @Override
    public Phase getPhase() {
        return Phase.AWAITING_RESULT_APPROVAL;
    }

    @Override
    public ReviewView toView() {
        return new ReviewView(getId(), getTool(), getInput(), getStartedAt(), getPhase(), output, outputError);
    }

    CompletableFuture<OutputDecision> decision() {
        return decision;
    }
}
