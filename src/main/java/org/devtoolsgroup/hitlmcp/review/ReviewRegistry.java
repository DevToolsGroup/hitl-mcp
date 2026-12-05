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

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;

/**
 * Holds the pending reviews and connects the blocked tool calls with the user's decisions.
 * Every change is published as a {@link ReviewEvent}, which the WebSocket handler forwards to the browser.
 */
@Component
@RequiredArgsConstructor
public class ReviewRegistry {

    private final Map<String, Review> reviews = new ConcurrentHashMap<>();
    private final ApplicationEventPublisher events;

    /** Registers a new invocation, waiting for call approval. */
    public InputReview create(String tool, String input) {
        InputReview review = new InputReview(UUID.randomUUID().toString(), tool, input, Instant.now());
        reviews.put(review.getId(), review);
        publishUpdate(review);
        return review;
    }

    /**
     * Registers a new invocation whose call needs no approval, already in the {@link Phase#EXECUTING} phase.
     * Used when only the result is reviewed.
     */
    public ExecutingReview createExecuting(String tool, String input) {
        ExecutingReview review = new InputReview(UUID.randomUUID().toString(), tool, input, Instant.now())
                .toExecutingReview();
        reviews.put(review.getId(), review);
        publishUpdate(review);
        return review;
    }

    /** Blocks until the user decides whether the tool may be called. */
    public InputDecision awaitCallApproval(InputReview review) {
        return await(review.decision());
    }

    /**
     * Moves an approved call to the {@link Phase#EXECUTING} phase.
     *
     * @param decision the user's decision for the call, as returned by {@link #awaitCallApproval(InputReview)}
     * @throws IllegalArgumentException if the decision does not approve the call
     */
    public ExecutingReview startExecution(InputReview review, InputDecision decision) {
        if (!decision.approved()) {
            throw new IllegalArgumentException("Review " + review.getId() + " was not approved.");
        }
        ExecutingReview executingReview = review.toExecutingReview();
        replace(review, executingReview);
        return executingReview;
    }

    /** Shows the result to the user and blocks until they decide whether it may be returned. */
    public OutputDecision awaitResultApproval(ExecutingReview review, String output, boolean outputError) {
        OutputReview outputReview = review.toOutputReview(output, outputError);
        replace(review, outputReview);
        return await(outputReview.decision());
    }

    public void remove(Review review) {
        if (reviews.remove(review.getId()) != null) {
            events.publishEvent(new ReviewEvent.Removed(review.getId()));
        }
    }

    /**
     * Applies a decision coming from the browser.
     * An {@link InputDecision} applies only to an {@link InputReview}, an {@link OutputDecision} only to an
     * {@link OutputReview}. The first decision wins; late, duplicate or out-of-phase decisions are ignored.
     *
     * @return false if the review does not exist or is not in the phase the decision answers any more
     */
    public boolean decide(Decision decision) {
        Review review = reviews.get(decision.id());
        return switch (decision) {
            case InputDecision input -> review instanceof InputReview r && r.decision().complete(input);
            case OutputDecision output -> review instanceof OutputReview r && r.decision().complete(output);
        };
    }

    /** All pending reviews, oldest first. */
    public List<ReviewView> snapshot() {
        return reviews.values().stream()
                .map(Review::toView)
                .sorted(Comparator.comparing(ReviewView::startedAt))
                .toList();
    }

    /**
     * Replaces a phase of a review with the next one.
     * The stored phase is compared by reference, so the result does not depend on how reviews define equals.
     */
    private void replace(Review current, Review next) {
        Review stored = reviews.compute(current.getId(), (id, review) -> review == current ? next : review);
        if (stored != next) {
            throw new IllegalStateException("Review " + current.getId() + " is not in phase " + current.getPhase()
                    + " any more.");
        }
        publishUpdate(next);
    }

    private void publishUpdate(Review review) {
        events.publishEvent(new ReviewEvent.Updated(review.toView()));
    }

    private static <D extends Decision> D await(CompletableFuture<D> decision) {
        try {
            return decision.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ReviewInterruptedException();
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause());
        }
    }
}
