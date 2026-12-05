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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Timeout(10)
class ReviewRegistryTest {

    private final List<Object> events = new CopyOnWriteArrayList<>();
    private final ReviewRegistry registry = new ReviewRegistry(events::add);

    @AfterEach
    void clearInterruptFlag() {
        Thread.interrupted();
    }

    @Test
    void createRegistersReviewAwaitingCallApproval() {
        InputReview review = registry.create("tool", "input");

        assertThat(review.getId()).isNotBlank();
        assertThat(review.getPhase()).isEqualTo(Phase.AWAITING_CALL_APPROVAL);
        assertThat(registry.snapshot()).singleElement().satisfies(view -> {
            assertThat(view.id()).isEqualTo(review.getId());
            assertThat(view.tool()).isEqualTo("tool");
            assertThat(view.input()).isEqualTo("input");
            assertThat(view.phase()).isEqualTo(Phase.AWAITING_CALL_APPROVAL);
            assertThat(view.output()).isNull();
        });
        assertThat(events).singleElement().isInstanceOf(ReviewEvent.Updated.class);
    }

    @Test
    void createExecutingRegistersReviewInExecutingPhase() {
        ExecutingReview review = registry.createExecuting("tool", "input");

        assertThat(review.getId()).isNotBlank();
        assertThat(review.getPhase()).isEqualTo(Phase.EXECUTING);
        assertThat(registry.snapshot()).singleElement().satisfies(view -> {
            assertThat(view.id()).isEqualTo(review.getId());
            assertThat(view.tool()).isEqualTo("tool");
            assertThat(view.input()).isEqualTo("input");
            assertThat(view.phase()).isEqualTo(Phase.EXECUTING);
        });
        assertThat(events).singleElement().isInstanceOf(ReviewEvent.Updated.class);
    }

    @Test
    void executingReviewCreatedDirectlyMovesToResultApproval() {
        ExecutingReview review = registry.createExecuting("tool", "input");
        CompletableFuture<OutputDecision> waiting =
                CompletableFuture.supplyAsync(() -> registry.awaitResultApproval(review, "out", false));
        while (registry.snapshot().getFirst().phase() != Phase.AWAITING_RESULT_APPROVAL) {
            Thread.onSpinWait();
        }

        assertThat(registry.decide(new OutputDecision(review.getId(), true, null))).isTrue();

        assertThat(waiting.join().approved()).isTrue();
    }

    @Test
    void createExecutingRejectsCallDecisions() {
        ExecutingReview review = registry.createExecuting("tool", "input");

        assertThat(registry.decide(new InputDecision(review.getId(), true, null))).isFalse();
    }

    @Test
    void reviewsGetUniqueIds() {
        assertThat(registry.create("t", "a").getId()).isNotEqualTo(registry.create("t", "a").getId());
        assertThat(registry.snapshot()).hasSize(2);
    }

    @Test
    void awaitCallApprovalBlocksUntilDecided() throws Exception {
        InputReview review = registry.create("tool", "input");
        CompletableFuture<InputDecision> waiting =
                CompletableFuture.supplyAsync(() -> registry.awaitCallApproval(review));

        assertThat(waiting).isNotDone();
        InputDecision decision = new InputDecision(review.getId(), true, "ok");
        assertThat(registry.decide(decision)).isTrue();

        assertThat(waiting.get(5, TimeUnit.SECONDS)).isEqualTo(decision);
    }

    @Test
    void firstDecisionWins() {
        InputReview review = registry.create("tool", "input");

        assertThat(registry.decide(new InputDecision(review.getId(), true, null))).isTrue();
        assertThat(registry.decide(new InputDecision(review.getId(), false, null))).isFalse();

        assertThat(registry.awaitCallApproval(review).approved()).isTrue();
    }

    @Test
    void decisionForUnknownReviewIsIgnored() {
        assertThat(registry.decide(new InputDecision("missing", true, null))).isFalse();
    }

    @Test
    void decisionForAnotherPhaseIsIgnored() {
        InputReview review = registry.create("tool", "input");

        assertThat(registry.decide(new OutputDecision(review.getId(), true, null)))
                .isFalse();
    }

    @Test
    void nothingCanBeDecidedWhileExecuting() {
        InputReview review = registry.create("tool", "input");
        InputDecision approval = new InputDecision(review.getId(), true, null);
        registry.decide(approval);
        ExecutingReview executingReview = registry.startExecution(review, approval);

        assertThat(executingReview.getPhase()).isEqualTo(Phase.EXECUTING);
        assertThat(executingReview.getInputReview()).isSameAs(review);
        assertThat(registry.snapshot()).singleElement()
                .satisfies(view -> assertThat(view.phase()).isEqualTo(Phase.EXECUTING));
        assertThat(registry.decide(new InputDecision(review.getId(), true, null)))
                .isFalse();
        assertThat(((ReviewEvent.Updated) events.getLast()).review().phase()).isEqualTo(Phase.EXECUTING);
    }

    @Test
    void resultApprovalShowsOutputAndWaitsForNewDecision() throws Exception {
        InputReview review = registry.create("tool", "input");
        registry.decide(new InputDecision(review.getId(), true, null));
        ExecutingReview executingReview = registry.startExecution(review, registry.awaitCallApproval(review));

        CompletableFuture<OutputDecision> waiting = CompletableFuture.supplyAsync(
                () -> registry.awaitResultApproval(executingReview, "output", true));
        // Wait until the result is published; the earlier call decision must not satisfy the result phase.
        while (registry.snapshot().getFirst().phase() != Phase.AWAITING_RESULT_APPROVAL) {
            Thread.onSpinWait();
        }
        assertThat(waiting).isNotDone();

        ReviewView view = registry.snapshot().getFirst();
        assertThat(view.phase()).isEqualTo(Phase.AWAITING_RESULT_APPROVAL);
        assertThat(view.output()).isEqualTo("output");
        assertThat(view.outputError()).isTrue();

        OutputDecision decision = new OutputDecision(review.getId(), true, null, "updated");
        assertThat(registry.decide(decision)).isTrue();
        assertThat(waiting.get(5, TimeUnit.SECONDS)).isEqualTo(decision);
    }

    @Test
    void resultApprovalReplacesExecutingReviewWithOutputReview() throws Exception {
        InputReview review = registry.create("tool", "input");
        InputDecision approval = new InputDecision(review.getId(), true, null);
        registry.decide(approval);
        ExecutingReview executingReview = registry.startExecution(review, approval);
        events.clear();

        CompletableFuture<OutputDecision> waiting = CompletableFuture.supplyAsync(
                () -> registry.awaitResultApproval(executingReview, "output", false));
        while (events.isEmpty()) {
            Thread.onSpinWait();
        }

        assertThat(executingReview.getPhase()).isEqualTo(Phase.EXECUTING);
        assertThat(events).singleElement().satisfies(event -> {
            ReviewView view = ((ReviewEvent.Updated) event).review();
            assertThat(view.id()).isEqualTo(review.getId());
            assertThat(view.tool()).isEqualTo("tool");
            assertThat(view.input()).isEqualTo("input");
            assertThat(view.startedAt()).isEqualTo(review.getStartedAt());
            assertThat(view.output()).isEqualTo("output");
        });
        // A late decision for the call must not reach the result.
        assertThat(registry.decide(new InputDecision(review.getId(), false, null)))
                .isFalse();
        assertThat(waiting).isNotDone();

        registry.decide(new OutputDecision(review.getId(), true, null));
        assertThat(waiting.get(5, TimeUnit.SECONDS).approved()).isTrue();
    }

    @Test
    void eachPhaseTakesValuesFromItsPredecessor() {
        InputReview input = new InputReview("id", "tool", "input", Instant.EPOCH);

        ExecutingReview executing = input.toExecutingReview();
        OutputReview output = executing.toOutputReview("result", true);

        assertThat(executing.getInputReview()).isSameAs(input);
        assertThat(executing.toView()).isEqualTo(
                new ReviewView("id", "tool", "input", Instant.EPOCH, Phase.EXECUTING, null, false));
        assertThat(output.getExecutingReview()).isSameAs(executing);
        assertThat(output.getId()).isEqualTo("id");
        assertThat(output.getTool()).isEqualTo("tool");
        assertThat(output.getInput()).isEqualTo("input");
        assertThat(output.getStartedAt()).isEqualTo(Instant.EPOCH);
        assertThat(output.getPhase()).isEqualTo(Phase.AWAITING_RESULT_APPROVAL);
        assertThat(output.toView()).isEqualTo(
                new ReviewView("id", "tool", "input", Instant.EPOCH, Phase.AWAITING_RESULT_APPROVAL, "result", true));
    }

    @Test
    void startExecutionOfRemovedReviewFails() {
        InputReview review = registry.create("tool", "input");
        registry.remove(review);

        assertThatThrownBy(() -> registry.startExecution(review, new InputDecision(review.getId(), true, null)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void startExecutionOfDeniedReviewFails() {
        InputReview review = registry.create("tool", "input");
        events.clear();

        assertThatThrownBy(() -> registry.startExecution(review, new InputDecision(review.getId(), false, "no")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(registry.snapshot()).singleElement()
                .satisfies(view -> assertThat(view.phase()).isEqualTo(Phase.AWAITING_CALL_APPROVAL));
        assertThat(events).isEmpty();
    }

    @Test
    void removePublishesRemovedOnce() {
        InputReview review = registry.create("tool", "input");
        events.clear();

        registry.remove(review);
        registry.remove(review);

        assertThat(events).containsExactly(new ReviewEvent.Removed(review.getId()));
        assertThat(registry.snapshot()).isEmpty();
        assertThat(registry.decide(new InputDecision(review.getId(), true, null)))
                .isFalse();
    }

    @Test
    void interruptedWaitThrowsAndKeepsInterruptFlag() {
        InputReview review = registry.create("tool", "input");
        Thread.currentThread().interrupt();

        assertThatThrownBy(() -> registry.awaitCallApproval(review)).isInstanceOf(ReviewInterruptedException.class);
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }

    @Test
    void snapshotIsOrderedByStartTime() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            ids.add(registry.create("tool", "input " + i).getId());
        }

        List<ReviewView> snapshot = registry.snapshot();

        assertThat(snapshot).extracting(ReviewView::startedAt).isSorted();
        assertThat(snapshot).extracting(ReviewView::id).containsExactlyInAnyOrderElementsOf(ids);
    }
}
