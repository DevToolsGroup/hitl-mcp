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

import lombok.extern.slf4j.Slf4j;
import org.devtoolsgroup.hitlmcp.HitlMcpTools;
import org.devtoolsgroup.hitlmcp.SkipApproval;
import org.devtoolsgroup.hitlmcp.history.HistoryWriter;
import org.devtoolsgroup.hitlmcp.review.ReviewProperties;
import org.devtoolsgroup.hitlmcp.review.ReviewRegistry;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.ai.tool.support.ToolUtils;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Configuration
public class ToolsConfig {

    /**
     * The only tool source the MCP server sees: every {@code @Tool} method of every {@link HitlMcpTools} bean,
     * wrapped in {@link InterceptingToolCallback}.
     * Tools annotated with {@link SkipApproval} are wrapped too, so their calls are still written to the history.
     * <p>
     * Spring AI also publishes any other {@link ToolCallbackProvider} or {@link ToolCallback} bean, without review,
     * so applications must not declare such beans.
     */
    @Bean
    public ToolCallbackProvider interceptedTools(ListableBeanFactory beanFactory, ReviewRegistry reviews,
                                                 HistoryWriter historyWriter, ReviewProperties reviewProperties) {
        Object[] toolObjects = beanFactory.getBeansWithAnnotation(HitlMcpTools.class).values().toArray();
        ToolCallback[] tools = MethodToolCallbackProvider.builder()
                .toolObjects(toolObjects)
                .build()
                .getToolCallbacks();
        Map<String, SkipApproval> skipApprovals = skipApprovals(toolObjects);
        return ToolCallbackProvider.from(Arrays.stream(tools)
                .map(tool -> {
                    SkipApproval skip = skipApprovals.get(tool.getToolDefinition().name());
                    boolean skipInput = skip != null && skip.skipInputApproval();
                    boolean skipResult = skip != null && skip.skipResultApproval();
                    if (skipInput || skipResult) {
                        log.info("Tool '{}' skips {}", tool.getToolDefinition().name(),
                                skipInput && skipResult ? "input and result approval"
                                        : skipInput ? "input approval" : "result approval");
                    }
                    return (ToolCallback) new InterceptingToolCallback(tool, reviews, historyWriter,
                            reviewProperties, skipInput, skipResult);
                })
                .toList());
    }

    /**
     * {@link SkipApproval} annotations of the tool objects, by tool name.
     * The methods are found the way {@link MethodToolCallbackProvider} finds them, and named the way it names them,
     * so the names match those of the tool callbacks.
     *
     * @throws IllegalStateException if {@link SkipApproval} is on a method without {@link Tool}
     */
    static Map<String, SkipApproval> skipApprovals(Object[] toolObjects) {
        Map<String, SkipApproval> skipApprovals = new HashMap<>();
        for (Object toolObject : toolObjects) {
            Class<?> type = AopUtils.isAopProxy(toolObject)
                    ? AopUtils.getTargetClass(toolObject)
                    : toolObject.getClass();
            for (Method method : ReflectionUtils.getDeclaredMethods(type)) {
                SkipApproval skip = AnnotationUtils.findAnnotation(method, SkipApproval.class);
                if (skip == null) {
                    continue;
                }
                if (AnnotationUtils.findAnnotation(method, Tool.class) == null) {
                    throw new IllegalStateException("@" + SkipApproval.class.getSimpleName() + " on "
                            + type.getName() + "." + method.getName() + " has no effect: the method is not a @"
                            + Tool.class.getSimpleName() + ".");
                }
                skipApprovals.put(ToolUtils.getToolName(method), skip);
            }
        }
        return skipApprovals;
    }
}
