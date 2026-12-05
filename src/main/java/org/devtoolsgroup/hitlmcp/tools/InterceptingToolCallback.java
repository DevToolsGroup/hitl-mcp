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

package org.devtoolsgroup.hitlmcp.tools;

import org.devtoolsgroup.hitlmcp.SkipApproval;
import org.devtoolsgroup.hitlmcp.history.HistoryRecord;
import org.devtoolsgroup.hitlmcp.history.HistoryRecord.Status;
import org.devtoolsgroup.hitlmcp.history.HistoryWriter;
import org.devtoolsgroup.hitlmcp.review.InputDecision;
import org.devtoolsgroup.hitlmcp.review.ExecutingReview;
import org.devtoolsgroup.hitlmcp.review.InputReview;
import org.devtoolsgroup.hitlmcp.review.OutputDecision;
import org.devtoolsgroup.hitlmcp.review.ReviewDeniedException;
import org.devtoolsgroup.hitlmcp.review.ReviewInterruptedException;
import org.devtoolsgroup.hitlmcp.review.Review;
import org.devtoolsgroup.hitlmcp.review.ReviewProperties;
import org.devtoolsgroup.hitlmcp.review.ReviewRegistry;
import lombok.AccessLevel;
import lombok.Getter;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

import java.time.Instant;
import java.util.UUID;

/**
 * Decorator around a real tool. Every invocation passes through here, so this is the single place
 * where cross-cutting behaviour is applied: the user approves the call, then approves the result,
 * and the outcome is written to the history file.
 * <p>
 * Either approval can be skipped for a tool annotated with {@link SkipApproval}.
 * A call that skips both does not appear on the review page; it is still written to the history.
 */
public class InterceptingToolCallback implements ToolCallback {

    private final ToolCallback delegate;
    private final ReviewRegistry reviews;
    private final HistoryWriter historyWriter;
    private final ReviewProperties reviewProperties;
    @Getter(AccessLevel.PACKAGE)
    private final boolean skipInputApproval;
    @Getter(AccessLevel.PACKAGE)
    private final boolean skipResultApproval;

    /** A tool whose call and result are both approved by the user. */
    public InterceptingToolCallback(ToolCallback delegate, ReviewRegistry reviews, HistoryWriter historyWriter,
                                    ReviewProperties reviewProperties) {
        this(delegate, reviews, historyWriter, reviewProperties, false, false);
    }

    public InterceptingToolCallback(ToolCallback delegate, ReviewRegistry reviews, HistoryWriter historyWriter,
                                    ReviewProperties reviewProperties, boolean skipInputApproval,
                                    boolean skipResultApproval) {
        this.delegate = delegate;
        this.reviews = reviews;
        this.historyWriter = historyWriter;
        this.reviewProperties = reviewProperties;
        this.skipInputApproval = skipInputApproval;
        this.skipResultApproval = skipResultApproval;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        String result = null;
        RuntimeException error = null;
        try {
            result = reviewedCall(toolInput, toolContext);
        } catch (RuntimeException e) {
            error = e;
        }
        return returnToAgent(result, error);
    }

    /**
     * The only place that calls the real tool, so a breakpoint here shows exactly what the tool receives.
     * If it is not hit, the tool was not called.
     */
    private String callDelegate(String toolInput, ToolContext toolContext) {
        return toolContext == null ? delegate.call(toolInput) : delegate.call(toolInput, toolContext);
    }

    /**
     * The only exit of {@link #call(String, ToolContext)}, so a breakpoint here shows exactly what the agent gets:
     * either the result or the exception, which the MCP server reports to the agent as a tool error.
     */
    private static String returnToAgent(String result, RuntimeException error) {
        if (error != null) {
            throw error;
        }
        return result;
    }

    private String reviewedCall(String toolInput, ToolContext toolContext) {
        if (skipInputApproval && skipResultApproval) {
            return unreviewedCall(toolInput, toolContext);
        }
        String tool = delegate.getToolDefinition().name();
        Review review = skipInputApproval ? reviews.createExecuting(tool, toolInput) : reviews.create(tool, toolInput);
        Status status = Status.CANCELLED;
        String output = null;
        String updatedResult = null;
        String denialReason = null;
        try {
            ExecutingReview executingReview;
            if (review instanceof InputReview inputReview) {
                InputDecision callDecision = reviews.awaitCallApproval(inputReview);
                if (!callDecision.approved()) {
                    status = Status.CALL_DENIED;
                    denialReason = callDecision.denialReason();
                    throw new ReviewDeniedException("Invocation denied by user.", denialReason);
                }
                executingReview = reviews.startExecution(inputReview, callDecision);
            } else {
                executingReview = (ExecutingReview) review;
            }

            RuntimeException failure = null;
            try {
                output = callDelegate(toolInput, toolContext);
            } catch (RuntimeException e) {
                failure = e;
                output = String.valueOf(e.getMessage());
            }

            if (!skipResultApproval) {
                OutputDecision resultDecision = reviews.awaitResultApproval(executingReview, output, failure != null);
                if (!resultDecision.approved()) {
                    status = Status.RESULT_DENIED;
                    denialReason = resultDecision.denialReason();
                    throw new ReviewDeniedException("Result withheld by user.", denialReason);
                }
                if (resultDecision.hasUpdatedResult()) {
                    // The reviewer's text replaces the tool output, also when the tool failed.
                    // The prefix tells the agent that the result was replaced; history keeps the reviewer's text only.
                    updatedResult = resultDecision.updatedResult();
                    status = Status.COMPLETED;
                    return reviewProperties.updatedResultPrefix() + updatedResult;
                }
            }
            if (failure != null) {
                status = Status.FAILED;
                throw failure;
            }
            status = Status.COMPLETED;
            return output;
        } catch (ReviewInterruptedException e) {
            status = Status.CANCELLED;
            throw e;
        } finally {
            reviews.remove(review);
            historyWriter.append(new HistoryRecord(review.getId(), tool, review.getStartedAt(), Instant.now(),
                    status, denialReason, toolInput, output, updatedResult, skipInputApproval, skipResultApproval));
        }
    }

    /** A call that skips both approvals: nothing to show on the review page, so it is only written to the history. */
    private String unreviewedCall(String toolInput, ToolContext toolContext) {
        String id = UUID.randomUUID().toString();
        Instant startedAt = Instant.now();
        Status status = Status.FAILED;
        String output = null;
        try {
            output = callDelegate(toolInput, toolContext);
            status = Status.COMPLETED;
            return output;
        } catch (RuntimeException e) {
            output = String.valueOf(e.getMessage());
            throw e;
        } finally {
            historyWriter.append(new HistoryRecord(id, delegate.getToolDefinition().name(), startedAt, Instant.now(),
                    status, null, toolInput, output, null, true, true));
        }
    }
}
