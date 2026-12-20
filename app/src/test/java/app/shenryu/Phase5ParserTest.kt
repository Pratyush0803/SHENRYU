package app.shenryu

import app.shenryu.parsers.base.JsUnpacker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5ParserTest {

    @Test
    fun `JsUnpacker detects and unpacks PACKER payload`() {
        val packed = "eval(function(p,a,c,k,e,d){while(c--)if(k[c])p=p.replace(new RegExp('\\\\b'+c.toString(a)+'\\\\b','g'),k[c]);return p}('0 1=\"2\";',3,3,'var|url|https'.split('|')))"
        val unpacker = JsUnpacker(packed)
        assertTrue(unpacker.detect())
        assertEquals("var url=\"https\";", unpacker.unpack())
    }

    @Test
    fun `JsUnpacker returns false on plain script`() {
        val plain = "console.log('hello');"
        assertFalse(JsUnpacker(plain).detect())
    }
}
