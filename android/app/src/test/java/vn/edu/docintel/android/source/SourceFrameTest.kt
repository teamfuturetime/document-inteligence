package vn.edu.docintel.android.source

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class SourceFrameTest {
    @Test fun fractionalAndEdgeCoordinatesRemainInTheServerFrame() {
        val frame = SourceFrame(1200, 1550)
        val box = frame.box(0.25, 12.75, 1200.0, 1550.0)
        assertEquals(0.25, box.left, 0.0)
        assertEquals(1550.0, box.bottom, 0.0)
        assertEquals(frame, SourceFrame(1200, 1550))
    }
    @Test fun invalidAndNonFiniteGeometryCannotEnterTheViewer() {
        val frame = SourceFrame(100, 200)
        for (coords in listOf(
            listOf(-1.0, 0.0, 5.0, 5.0), listOf(0.0, -1.0, 5.0, 5.0),
            listOf(5.0, 0.0, 5.0, 5.0), listOf(10.0, 0.0, 5.0, 5.0),
            listOf(0.0, 8.0, 5.0, 5.0), listOf(0.0, 0.0, 101.0, 5.0),
            listOf(0.0, 0.0, 5.0, 201.0), listOf(Double.NaN, 0.0, 5.0, 5.0),
            listOf(0.0, 0.0, Double.POSITIVE_INFINITY, 5.0),
        )) assertThrows(IOException::class.java) { frame.box(coords[0], coords[1], coords[2], coords[3]) }
    }
}
