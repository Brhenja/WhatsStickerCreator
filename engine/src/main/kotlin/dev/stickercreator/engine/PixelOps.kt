package dev.stickercreator.engine

/** Operaciones sobre píxeles ARGB sin premultiplicar. */
object PixelOps {
    /** Vuelve transparente la zona conectada a (x, y) cuyo color difiere en [tolerance] o menos. */
    fun eraseConnected(pixels: IntArray, width: Int, height: Int, x: Int, y: Int, tolerance: Int): Boolean {
        if (x !in 0 until width || y !in 0 until height) return false
        val seed = pixels[y * width + x]
        if (seed ushr 24 == 0) return false
        fun matches(c: Int): Boolean = c ushr 24 != 0 &&
            near(c, seed, 16, tolerance) && near(c, seed, 8, tolerance) && near(c, seed, 0, tolerance)

        var stack = IntArray(1024)
        var top = 0
        fun push(i: Int) {
            if (!matches(pixels[i])) return
            pixels[i] = 0 // marcado como visitado
            if (top == stack.size) stack = stack.copyOf(top * 2)
            stack[top++] = i
        }
        push(y * width + x)
        while (top > 0) {
            val i = stack[--top]
            val column = i % width
            if (column > 0) push(i - 1)
            if (column < width - 1) push(i + 1)
            if (i >= width) push(i - width)
            if (i < pixels.size - width) push(i + width)
        }
        return true
    }

    private fun near(a: Int, b: Int, shift: Int, tolerance: Int) =
        Math.abs(((a ushr shift) and 0xff) - ((b ushr shift) and 0xff)) <= tolerance

    /** Agrega un contorno blanco de unos [radius] píxeles alrededor de lo visible. */
    fun addOutline(pixels: IntArray, width: Int, height: Int, radius: Int) {
        // Distancia "chamfer" 3-4 en dos pasadas: lineal en la cantidad de píxeles.
        val far = Int.MAX_VALUE / 2
        val distance = IntArray(pixels.size) { if (pixels[it] ushr 24 >= 128) 0 else far }
        fun relax(i: Int, x: Int, y: Int, cost: Int) {
            if (x in 0 until width && y in 0 until height) {
                val candidate = distance[y * width + x] + cost
                if (candidate < distance[i]) distance[i] = candidate
            }
        }
        for (y in 0 until height) for (x in 0 until width) {
            val i = y * width + x
            relax(i, x - 1, y, 3); relax(i, x, y - 1, 3); relax(i, x - 1, y - 1, 4); relax(i, x + 1, y - 1, 4)
        }
        for (y in height - 1 downTo 0) for (x in width - 1 downTo 0) {
            val i = y * width + x
            relax(i, x + 1, y, 3); relax(i, x, y + 1, 3); relax(i, x + 1, y + 1, 4); relax(i, x - 1, y + 1, 4)
        }
        for (i in pixels.indices) {
            // El borde suavizado de la figura (distancia 0) también se funde con blanco.
            if (distance[i] <= radius * 3) pixels[i] = over(pixels[i], WHITE)
        }
    }

    /** Compone [top] sobre un fondo opaco. */
    private fun over(top: Int, background: Int): Int {
        val alpha = top ushr 24
        fun mix(shift: Int) =
            (((top ushr shift) and 0xff) * alpha + ((background ushr shift) and 0xff) * (255 - alpha)) / 255
        return (0xff shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    private const val WHITE = -1
}
