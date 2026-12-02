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

/**
 * A tool invocation whose call was approved and is running; there is nothing to decide.
 * Everything known about the invocation is taken from the {@link InputReview} this review was created from.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class ExecutingReview implements Review {

    @Getter
    private final InputReview inputReview;

    @Override
    public String getId() {
        return inputReview.getId();
    }

    @Override
    public String getTool() {
        return inputReview.getTool();
    }

    @Override
    public String getInput() {
        return inputReview.getInput();
    }

    @Override
    public Instant getStartedAt() {
        return inputReview.getStartedAt();
    }

    @Override
    public Phase getPhase() {
        return Phase.EXECUTING;
    }

    @Override
    public ReviewView toView() {
        return new ReviewView(getId(), getTool(), getInput(), getStartedAt(), getPhase(), null, false);
    }

    /** Creates the next phase, once the tool has returned. */
    OutputReview toOutputReview(String output, boolean outputError) {
        return new OutputReview(this, output, outputError);
    }
}
