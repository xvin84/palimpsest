package dev.xvin.palimpsest.desktop.data

import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.File

/** A file attachment, not a string with paths. Some Linux receivers expect URI lists instead. */
internal class AudioFilesTransfer(items: List<File>) : Transferable {
    private val files = items.map(File::getAbsoluteFile)
    private val uris = files.joinToString("\r\n", postfix = "\r\n") { it.toURI().toASCIIString() }

    override fun getTransferDataFlavors() = arrayOf(DataFlavor.javaFileListFlavor, uriList)
    override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.javaFileListFlavor || flavor == uriList
    override fun getTransferData(flavor: DataFlavor): Any = when (flavor) {
        DataFlavor.javaFileListFlavor -> files.toList()
        uriList -> uris
        else -> throw UnsupportedFlavorException(flavor)
    }

    private companion object {
        val uriList = DataFlavor("text/uri-list;class=java.lang.String")
    }
}
