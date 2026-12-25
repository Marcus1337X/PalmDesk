package io.palmdesk

import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TransferFilesTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun namesCannotEscapeSharedFolder() {
        for (name in listOf("..","../secret","a/b","a\\b","C:secret",".")) {
            assertThrows(IOException::class.java) { checkedChild(temp.root,name) }
        }
        assertEquals(File(temp.root,"文档.pdf"),checkedChild(temp.root,"文档.pdf"))
    }

    @Test fun duplicateNamesPreserveExistingData() = runTest {
        val source = temp.newFile().apply { writeText("新内容") }
        val dir = temp.newFolder()
        val first = File(dir,"a.zip").apply { writeText("旧内容") }
        publishImport(source,first)
        assertFalse(source.exists())
        assertEquals("旧内容",first.readText())
        assertEquals("新内容",File(dir,"a (1).zip").readText())
    }
}
