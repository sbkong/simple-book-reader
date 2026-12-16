package com.irochi.simplebookreader.domain.annotation

/**
 * The smallest box around the lines among [annotations] as they are drawn: each as thick as it is,
 * so a broad tape lies inside the box whole and not only its middle. [pageAspect] is the page's
 * width divided by its height; a line's thickness is a fraction of the page's width. The box never
 * leaves the page. Null when there is no line among them.
 */
fun boxAsDrawn(annotations: List<PageAnnotation>, pageAspect: Float): PageBox? =
    annotations.filterIsInstance<PageAnnotation.Ink>().mapNotNull { line ->
        boxAround(listOf(line))?.let { middle ->
            val across = line.stroke.widthOfPage / 2
            val down = across * pageAspect
            PageBox(middle.left - across, middle.top - down, middle.right + across, middle.bottom + down)
        }
    }.reduceOrNull { all, next ->
        // Not yet kept to the page: a broad line by the edge reaches past it until the last step.
        val left = minOf(all.left, next.left)
        val top = minOf(all.top, next.top)
        PageBox(left, top, maxOf(all.right, next.right), maxOf(all.bottom, next.bottom))
    }?.let { PageBox(maxOf(it.left, 0f), maxOf(it.top, 0f), minOf(it.right, 1f), minOf(it.bottom, 1f)) }
