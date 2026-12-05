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

import lombok.With;

/**
 * The user's answer to a tool result: whether it may be returned to the agent.
 *
 * @param id            the id of the review this decision answers
 * @param approved      true if the user pressed Accept
 * @param denialReason  optional text entered by the user, sent to the agent on denial
 * @param updatedResult optional text entered by the user;
 *                      if present and the result is accepted, the agent receives it instead of the tool output
 */
public record OutputDecision(@With String id, boolean approved, String denialReason, String updatedResult)
        implements Decision {

    public OutputDecision(String id, boolean approved, String denialReason) {
        this(id, approved, denialReason, null);
    }

    /** True if the user entered a replacement for the tool output. Blank text counts as no replacement. */
    public boolean hasUpdatedResult() {
        return updatedResult != null && !updatedResult.isBlank();
    }
}
