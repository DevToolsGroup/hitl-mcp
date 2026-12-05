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

package org.devtoolsgroup.hitlmcp;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Lets calls of a {@code @Tool} method of a {@link HitlMcpTools} class skip the user's approval.
 * Without attributes, both the call and its result are approved automatically:
 * the tool runs as soon as the agent calls it, the agent gets its result directly, and the call does not appear
 * on the review page. Each skipped approval is recorded in the history.
 * <pre>{@code
 * @Tool(name = "search", description = "...")
 * @SkipApproval(skipInputApproval = true, skipResultApproval = false)
 * public String search(String query) { ... }
 * }</pre>
 * The application does not start if this annotation is on a method without {@code @Tool}.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface SkipApproval {

    /** Calls the tool without asking the user to approve the call. */
    boolean skipInputApproval() default true;

    /** Returns the tool's result, or its error, to the agent without asking the user to approve it. */
    boolean skipResultApproval() default true;
}
