package io.github.black1552.vue.semantic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验证模板属性 / 插值里的简单引用检查：
 * 未导入、未声明的 missingVar / missingFn 被报告；已声明的 ok / declaredFn 不报告。
 */
class VueUnresolvedReferenceAnnotatorTest {

    @Test
    fun reportsOnlyUnresolvedSimpleAttributeAndInterpolationReferences() {
        val source = """
            <template>
              <div class="probe" :title="missingVar" @click="missingFn">{{ missingVar }}</div>
              <div :title="ok" @click="declaredFn">{{ ok }}</div>
              <ElBadge :value="ok" @click="declaredFn" />
            </template>

            <script setup>
            const ok = 'x'
            const type = 'js'
            function declaredFn() {
              return type + ok
            }
            </script>
        """.trimIndent()
        val refs = VueUnresolvedReferenceAnnotator().compute(source)
        assertEquals(
            listOf("missingVar", "missingFn", "missingVar"),
            refs.map { it.name },
        )
        assertTrue(refs.all { source.substring(it.start, it.end) == it.name })
    }

    @Test
    fun skipsExternalPropsTypesAndComplexExpressions() {
        val source = """
            <template>
              <div :title="someProp.foo" @click="doSomething(1)">{{ externalProp }}</div>
            </template>
            <script setup lang="ts">
            import type { SomeProps } from './types'
            const props = defineProps<SomeProps>()
            </script>
        """.trimIndent()
        val refs = VueUnresolvedReferenceAnnotator().compute(source)
        assertEquals(emptyList<String>(), refs.map { it.name })
    }
}
