package io.github.zzzyyylllty.sertraline.util

import org.graalvm.polyglot.PolyglotException
import org.junit.Assert.*
import org.junit.Test

class GraalJsScopeTest {
    private fun eval(code: String, vars: Map<String, Any?> = emptyMap()) = GraalJsUtil.evalScoped(code, "scope-test", vars)

    @Test fun topLevelDeclarationsCanRunAgainOnTheSameThread() {
        val script = "const k = 1; let j = 2; class C {}; function f() { return k + j } f()"
        assertEquals(3, eval(script).asInt())
        assertEquals(3, eval(script).asInt())
    }

    @Test fun runsDoNotLeakIntoEachOther() {
        eval("leaked = 1; var alsoLeaked = 2; function helper() {}", mapOf("player" to "Steve"))
        assertEquals(
            "undefined undefined undefined undefined",
            eval("[typeof leaked, typeof alsoLeaked, typeof helper, typeof player].join(' ')").asString()
        )
    }

    @Test fun completionValuesMatchTopLevelScripts() {
        assertEquals("yes", eval("if (true) { 'yes' } else { 'no' }").asString())
        assertTrue(eval("// only a comment").isNull)
        assertEquals(3, eval("'use strict'; x = 3; x").asInt())
    }

    @Test fun closuresKeepTheirOwnRunsVariables() {
        val callback = eval("() => player + ':' + counter", mapOf("player" to "Steve", "counter" to 1))
        eval("player", mapOf("player" to "Alex", "counter" to 2))
        assertEquals("Steve:1", callback.execute().asString())
    }

    @Test fun nestedRunsKeepTheOuterVariables() {
        val nested = Runnable { assertEquals(99, eval("value", mapOf("value" to 99)).asInt()) }
        assertEquals(10, eval("nested.run(); value", mapOf("value" to 10, "nested" to nested)).asInt())
    }

    @Test fun builtinsMathAndErrorsBehaveAsBefore() {
        assertEquals(5, eval("Math.min(value, 5)", mapOf("value" to 10, "Math" to Math::class.java)).asInt())
        assertEquals("[2,4]", eval("JSON.stringify([1, 2].map(x => x * 2))").asString())
        val error = assertThrows(PolyglotException::class.java) { eval("\n\nnull.x") }
        assertEquals("scope-test", error.sourceLocation.source.name)
        assertEquals(3, error.sourceLocation.startLine)
    }
}
