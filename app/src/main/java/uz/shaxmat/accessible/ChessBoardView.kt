package uz.shaxmat.accessible

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View

enum class BoardTheme {
    CLASSIC,
    HIGH_CONTRAST_DARK,
    HIGH_CONTRAST_LIGHT
}

class ChessBoardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var engine: ChessEngine? = null
    var flipped: Boolean = false
    var theme: BoardTheme = BoardTheme.CLASSIC
        set(value) {
            field = value
            invalidate()
        }

    var selectedSq: SquareCoord? = null
    var legalTargets: List<Move> = emptyList()
    var focusSq: SquareCoord = SquareCoord(6, 4)

    var onSquareClicked: ((r: Int, c: Int) -> Unit)? = null
    var onSquareFocused: ((r: Int, c: Int) -> Unit)? = null

    private val sqPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val piecePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val coordPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun pieceSymbol(p: Piece): String = when ("${p.color}${p.type}") {
        "wp" -> "♙"
        "wn" -> "♘"
        "wb" -> "♗"
        "wr" -> "♖"
        "wq" -> "♕"
        "wk" -> "♔"
        "bp" -> "♟"
        "bn" -> "♞"
        "bb" -> "♝"
        "br" -> "♜"
        "bq" -> "♛"
        "bk" -> "♚"
        else -> ""
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, w)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = width.coerceAtMost(height).toFloat()
        val sqSize = size / 8f

        val (lightCol, darkCol, selCol, focusCol) = when (theme) {
            BoardTheme.CLASSIC -> arrayOf(
                Color.parseColor("#F0D9B5"),
                Color.parseColor("#B58863"),
                Color.parseColor("#F6F669"),
                Color.parseColor("#00E5FF")
            )
            BoardTheme.HIGH_CONTRAST_DARK -> arrayOf(
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#2A2A2A"),
                Color.parseColor("#00FF00"),
                Color.parseColor("#FFFF00")
            )
            BoardTheme.HIGH_CONTRAST_LIGHT -> arrayOf(
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#6B6B6B"),
                Color.parseColor("#FFEB3B"),
                Color.parseColor("#D50000")
            )
        }

        val lastMove = engine?.history?.lastOrNull()

        for (vr in 0..7) {
            for (vc in 0..7) {
                val r = if (flipped) 7 - vr else vr
                val c = if (flipped) 7 - vc else vc
                val left = vc * sqSize
                val top = vr * sqSize

                val isLight = (r + c) % 2 == 0
                sqPaint.color = if (isLight) lightCol else darkCol
                canvas.drawRect(left, top, left + sqSize, top + sqSize, sqPaint)

                if (lastMove != null &&
                    ((lastMove.move.fromR == r && lastMove.move.fromC == c) ||
                        (lastMove.move.toR == r && lastMove.move.toC == c))
                ) {
                    sqPaint.color = Color.argb(95, 250, 204, 21)
                    canvas.drawRect(left, top, left + sqSize, top + sqSize, sqPaint)
                }

                if (selectedSq?.r == r && selectedSq?.c == c) {
                    sqPaint.color = selCol
                    canvas.drawRect(left, top, left + sqSize, top + sqSize, sqPaint)
                }

                val isLegal = legalTargets.any { it.toR == r && it.toC == c }
                val piece = engine?.getPiece(r, c)
                if (isLegal) {
                    if (piece != null) {
                        strokePaint.color = Color.RED
                        strokePaint.strokeWidth = sqSize * 0.09f
                        canvas.drawCircle(left + sqSize / 2f, top + sqSize / 2f, sqSize * 0.42f, strokePaint)
                    } else {
                        sqPaint.color = Color.argb(210, 0, 140, 255)
                        canvas.drawCircle(left + sqSize / 2f, top + sqSize / 2f, sqSize * 0.18f, sqPaint)
                    }
                }

                if (focusSq.r == r && focusSq.c == c) {
                    strokePaint.color = focusCol
                    strokePaint.strokeWidth = sqSize * 0.08f
                    canvas.drawRect(left + 2f, top + 2f, left + sqSize - 2f, top + sqSize - 2f, strokePaint)
                }

                if (piece != null) {
                    piecePaint.textSize = sqSize * 0.72f
                    piecePaint.color = if (piece.color == ChessEngine.WHITE) Color.WHITE else Color.BLACK
                    // High-contrast outline for piece visibility
                    piecePaint.setShadowLayer(4f, 0f, 0f, if (piece.color == ChessEngine.WHITE) Color.BLACK else Color.WHITE)
                    val yPos = top + sqSize * 0.76f
                    canvas.drawText(pieceSymbol(piece), left + sqSize / 2f, yPos, piecePaint)
                }

                // Coordinates on edges
                coordPaint.textSize = sqSize * 0.22f
                coordPaint.color = if (isLight) Color.BLACK else Color.WHITE
                if (vr == 7) {
                    canvas.drawText(ChessEngine.FILES[c].toString(), left + sqSize * 0.8f, top + sqSize * 0.94f, coordPaint)
                }
                if (vc == 0) {
                    canvas.drawText(ChessEngine.RANKS[r].toString(), left + sqSize * 0.08f, top + sqSize * 0.25f, coordPaint)
                }
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val size = width.coerceAtMost(height).toFloat()
            val sqSize = size / 8f
            val vc = (event.x / sqSize).toInt().coerceIn(0, 7)
            val vr = (event.y / sqSize).toInt().coerceIn(0, 7)
            val r = if (flipped) 7 - vr else vr
            val c = if (flipped) 7 - vc else vc
            focusSq = SquareCoord(r, c)
            invalidate()
            onSquareClicked?.invoke(r, c)
            performClick()
            return true
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val step = if (flipped) -1 else 1
        var nr = focusSq.r
        var nc = focusSq.c
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> nr = (nr - step).coerceIn(0, 7)
            KeyEvent.KEYCODE_DPAD_DOWN -> nr = (nr + step).coerceIn(0, 7)
            KeyEvent.KEYCODE_DPAD_LEFT -> nc = (nc - step).coerceIn(0, 7)
            KeyEvent.KEYCODE_DPAD_RIGHT -> nc = (nc + step).coerceIn(0, 7)
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_DPAD_CENTER -> {
                onSquareClicked?.invoke(nr, nc)
                return true
            }
            else -> return super.onKeyDown(keyCode, event)
        }
        focusSq = SquareCoord(nr, nc)
        invalidate()
        onSquareFocused?.invoke(nr, nc)
        return true
    }
}
