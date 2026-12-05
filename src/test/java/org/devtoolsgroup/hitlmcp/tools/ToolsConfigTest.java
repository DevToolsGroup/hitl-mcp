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

import org.devtoolsgroup.hitlmcp.HitlMcpTools;
import org.devtoolsgroup.hitlmcp.SkipApproval;
import org.devtoolsgroup.hitlmcp.history.HistoryWriter;
import org.devtoolsgroup.hitlmcp.review.ReviewProperties;
import org.devtoolsgroup.hitlmcp.review.ReviewRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class ToolsConfigTest {

    @HitlMcpTools
    public static class MixedTools {

        @Tool(description = "Reviewed")
        public String reviewed() {
            return "";
        }

        @Tool(description = "Skips both")
        @SkipApproval
        public String skipsBoth() {
            return "";
        }

        @Tool(name = "skips_input", description = "Skips the call approval")
        @SkipApproval(skipInputApproval = true, skipResultApproval = false)
        public String skipsInput() {
            return "";
        }

        @Tool(description = "Skips the result approval")
        @SkipApproval(skipInputApproval = false, skipResultApproval = true)
        public String skipsResult() {
            return "";
        }
    }

    @HitlMcpTools
    public static class SkipApprovalWithoutTool {

        @SkipApproval
        public String notATool() {
            return "";
        }
    }

    private static Map<String, InterceptingToolCallback> interceptedTools(Object toolObject) {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        beanFactory.addBean("tools", toolObject);
        ToolCallback[] tools = new ToolsConfig()
                .interceptedTools(beanFactory, new ReviewRegistry(event -> { }), mock(HistoryWriter.class),
                        new ReviewProperties(""))
                .getToolCallbacks();
        return Arrays.stream(tools)
                .map(InterceptingToolCallback.class::cast)
                .collect(Collectors.toMap(tool -> tool.getToolDefinition().name(), Function.identity()));
    }

    @Test
    void appliesSkipApprovalOfEachTool() {
        Map<String, InterceptingToolCallback> tools = interceptedTools(new MixedTools());

        assertThat(tools).containsOnlyKeys("reviewed", "skipsBoth", "skips_input", "skipsResult");
        assertThat(tools.get("reviewed").isSkipInputApproval()).isFalse();
        assertThat(tools.get("reviewed").isSkipResultApproval()).isFalse();
        assertThat(tools.get("skipsBoth").isSkipInputApproval()).as("default").isTrue();
        assertThat(tools.get("skipsBoth").isSkipResultApproval()).as("default").isTrue();
        assertThat(tools.get("skips_input").isSkipInputApproval()).isTrue();
        assertThat(tools.get("skips_input").isSkipResultApproval()).isFalse();
        assertThat(tools.get("skipsResult").isSkipInputApproval()).isFalse();
        assertThat(tools.get("skipsResult").isSkipResultApproval()).isTrue();
    }

    @Test
    void findsSkipApprovalOnProxiedTools() {
        ProxyFactory proxyFactory = new ProxyFactory(new MixedTools());
        proxyFactory.setProxyTargetClass(true);

        Map<String, InterceptingToolCallback> tools = interceptedTools(proxyFactory.getProxy());

        assertThat(tools.get("skipsBoth").isSkipInputApproval()).isTrue();
        assertThat(tools.get("skips_input").isSkipResultApproval()).isFalse();
        assertThat(tools.get("reviewed").isSkipInputApproval()).isFalse();
    }

    @Test
    void rejectsSkipApprovalOnMethodWithoutTool() {
        assertThatThrownBy(() -> ToolsConfig.skipApprovals(new Object[]{new SkipApprovalWithoutTool()}))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SkipApprovalWithoutTool.notATool")
                .hasMessageContaining("not a @Tool");
    }
}
