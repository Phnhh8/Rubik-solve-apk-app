package com.example.puzzle

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Runs the bundled, 100% offline 10-puzzle mathematical solver & geometry engine
 * inside an isolated, zero-network headless WebView renderer process.
 */
class PuzzleEngineBridge(private val context: Context) {
    private var webView: WebView? = null
    private var readyDeferred = CompletableDeferred<Unit>()
    private val callMutex = Mutex()
    private val activeEvalDeferreds = mutableSetOf<CompletableDeferred<String>>()
    private var initializing = false
    private var destroyed = false

    private fun resetEngineState(cause: Throwable? = null) {
        val old = webView
        webView = null
        initializing = false
        val err = cause ?: IllegalStateException("Puzzle engine renderer restarted.")
        if (!readyDeferred.isCompleted) {
            readyDeferred.completeExceptionally(err)
        }
        readyDeferred = CompletableDeferred()
        synchronized(activeEvalDeferreds) {
            activeEvalDeferreds.forEach {
                if (!it.isCompleted) it.completeExceptionally(err)
            }
            activeEvalDeferreds.clear()
        }
        runCatching { old?.destroy() }
    }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun ensureInitialized() {
        if (destroyed) throw IllegalStateException("PuzzleEngineBridge has been destroyed.")
        val currentDeferred = withContext(Dispatchers.Main) {
            if (!initializing) {
                initializing = true
                val targetDeferred = CompletableDeferred<Unit>()
                readyDeferred = targetDeferred
                val cachedScript = runCatching {
                    context.assets.open("puzzle_engine.js").bufferedReader().use { it.readText() }
                }.getOrElse { err ->
                    initializing = false
                    targetDeferred.completeExceptionally(err)
                    return@withContext targetDeferred
                }
                val wv = WebView(context.applicationContext).apply {
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.blockNetworkLoads = true
                    settings.domStorageEnabled = false
                    settings.databaseEnabled = false
                    setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (view !== webView) return
                            view?.evaluateJavascript(cachedScript) {
                                if (readyDeferred === targetDeferred && !targetDeferred.isCompleted) {
                                    targetDeferred.complete(Unit)
                                }
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: android.webkit.RenderProcessGoneDetail?,
                        ): Boolean {
                            android.util.Log.w(
                                "PuzzleEngineBridge",
                                "WebView renderer gone (didCrash=${detail?.didCrash()}); resetting engine cleanly.",
                            )
                            resetEngineState(IllegalStateException("Renderer process terminated."))
                            return true
                        }
                    }
                    loadDataWithBaseURL(
                        "about:blank",
                        "<!doctype html><html><body></body></html>",
                        "text/html",
                        "utf-8",
                        null,
                    )
                }
                webView = wv
            }
            readyDeferred
        }
        kotlinx.coroutines.withTimeout(15_000L) { currentDeferred.await() }
    }

    private suspend fun evalJsonString(jsExpr: String, timeoutMs: Long = 25_000L): String {
        ensureInitialized()
        return callMutex.withLock {
            withContext(Dispatchers.Main) {
                val wv = webView ?: run {
                    return@withContext ""
                }
                val deferred = CompletableDeferred<String>()
                synchronized(activeEvalDeferreds) { activeEvalDeferreds.add(deferred) }
                try {
                    wv.evaluateJavascript("(function(){return ($jsExpr);})()") { raw ->
                        if (!deferred.isCompleted) deferred.complete(decodeJsString(raw))
                    }
                    kotlinx.coroutines.withTimeout(timeoutMs) { deferred.await() }
                } finally {
                    synchronized(activeEvalDeferreds) { activeEvalDeferreds.remove(deferred) }
                }
            }
        }
    }

    private fun decodeJsString(raw: String?): String {
        if (raw == null || raw == "null") return ""
        return try {
            JSONArray("[$raw]").getString(0)
        } catch (_: Throwable) {
            raw.trim('"')
        }
    }

    private fun quoteList(items: List<String>): String =
        JSONArray(items).toString()

    private fun quoteIntArray(arr: IntArray): String =
        JSONArray(arr.toList()).toString()

    suspend fun warmup() {
        runCatching { evalJsonString("globalThis.PuzzleEngine.warmup()") }
    }

    suspend fun loadGeometries(): PuzzleGeometries? {
        return withContext(Dispatchers.Default) {
            val raw = evalJsonString("globalThis.PuzzleEngine.getGeometry()")
            if (raw.isBlank()) return@withContext null
            parseGeometries(JSONObject(raw))
        }
    }

    suspend fun scramble(puzzle: PuzzleType): ScrambleResponse {
        val raw = evalJsonString("globalThis.PuzzleEngine.scramble('${puzzle.id}')")
        val obj = JSONObject(raw)
        return ScrambleResponse(
            moves = obj.getJSONArray("moves").toStringList(),
            stickers = obj.getJSONArray("stickers").toStringList(),
            centerOri = obj.getJSONArray("centerOri").toIntArray(),
        )
    }

    suspend fun applyMoves(
        puzzle: PuzzleType,
        stickers: List<String>,
        moves: List<String>,
        centerOri: IntArray = IntArray(6),
    ): ApplyResponse {
        val expr = "globalThis.PuzzleEngine.applyMoves('${puzzle.id}', ${quoteList(stickers)}, ${quoteList(moves)}, ${quoteIntArray(centerOri)})"
        val raw = evalJsonString(expr)
        val obj = JSONObject(raw)
        return ApplyResponse(
            stickers = obj.getJSONArray("stickers").toStringList(),
            centerOri = obj.getJSONArray("centerOri").toIntArray(),
        )
    }

    suspend fun validate(puzzle: PuzzleType, stickers: List<String>): ValidationResponse {
        val expr = "globalThis.PuzzleEngine.validate('${puzzle.id}', ${quoteList(stickers)})"
        val raw = evalJsonString(expr)
        val obj = JSONObject(raw)
        return ValidationResponse(
            valid = obj.optBoolean("valid", false),
            error = if (obj.isNull("error")) null else obj.optString("error"),
        )
    }

    suspend fun solve(
        puzzle: PuzzleType,
        stickers: List<String>,
        centerOri: IntArray = IntArray(6),
    ): SolveResponse {
        val expr = "globalThis.PuzzleEngine.solve('${puzzle.id}', ${quoteList(stickers)}, ${quoteIntArray(centerOri)})"
        val raw = evalJsonString(expr)
        val obj = JSONObject(raw)
        if (!obj.optBoolean("ok", false)) {
            return SolveResponse(ok = false, error = obj.optString("error", "Unable to solve this puzzle state."))
        }
        val phasesArr = obj.optJSONArray("phases") ?: JSONArray()
        val phases = (0 until phasesArr.length()).map { i ->
            val p = phasesArr.getJSONObject(i)
            SolutionPhase(
                name = p.getString("name"),
                start = p.getInt("start"),
                count = p.getInt("count"),
            )
        }
        return SolveResponse(
            ok = true,
            moves = obj.getJSONArray("moves").toStringList(),
            phases = phases,
        )
    }

    suspend fun invertMove(puzzle: PuzzleType, move: String): String {
        val escaped = JSONObject.quote(move)
        return evalJsonString("globalThis.PuzzleEngine.invertMove('${puzzle.id}', $escaped)")
    }

    suspend fun isSolved(
        puzzle: PuzzleType,
        stickers: List<String>,
        centerOri: IntArray = IntArray(6),
    ): Boolean {
        val expr = "String(globalThis.PuzzleEngine.isSolved('${puzzle.id}', ${quoteList(stickers)}, ${quoteIntArray(centerOri)}))"
        return evalJsonString(expr) == "true"
    }

    fun destroy() {
        destroyed = true
        resetEngineState(IllegalStateException("PuzzleEngineBridge has been destroyed."))
    }

    private fun parseGeometries(root: JSONObject): PuzzleGeometries {
        val g = root.getJSONObject("ghost")
        val basis = g.getJSONObject("basis")
        val ghostPiecesArr = g.getJSONArray("pieces")
        val ghostPieces = (0 until ghostPiecesArr.length()).map { i ->
            val po = ghostPiecesArr.getJSONObject(i)
            val bodyArr = po.getJSONArray("bodyTris")
            val bodyTris = (0 until bodyArr.length()).map { ti ->
                val tri = bodyArr.getJSONArray(ti)
                Triple(tri.getJSONObject(0).toVec3(), tri.getJSONObject(1).toVec3(), tri.getJSONObject(2).toVec3())
            }
            val flArr = po.getJSONArray("facelets")
            val facelets = (0 until flArr.length()).map { fi -> flArr.getJSONObject(fi).toGhostFacelet() }
            GhostPieceGeom(
                ix = po.getInt("ix"),
                iy = po.getInt("iy"),
                iz = po.getInt("iz"),
                centroid = po.getJSONObject("centroid").toVec3(),
                isCenterFace = if (po.isNull("isCenterFace")) null else po.optString("isCenterFace"),
                bodyTris = bodyTris,
                facelets = facelets,
            )
        }
        val ghostFlArr = g.getJSONArray("faceletsByIndex")
        val ghostByIndex = (0 until ghostFlArr.length()).map { ghostFlArr.getJSONObject(it).toGhostFacelet() }
        val ghostData = GhostGeomData(
            shellHalf = g.getDouble("shellHalf").toFloat(),
            ax = basis.getJSONObject("ax").toVec3(),
            ay = basis.getJSONObject("ay").toVec3(),
            az = basis.getJSONObject("az").toVec3(),
            pieces = ghostPieces,
            faceletsByIndex = ghostByIndex,
        )

        val m = root.getJSONObject("megaminx")
        val mOrder = m.getJSONArray("faceOrder").toStringList()
        val mNormals = m.getJSONObject("normals")
        val mBases = m.getJSONObject("bases")
        val mFacesObj = m.getJSONObject("faces")
        val mFaces = mutableMapOf<String, MegaFaceGeom>()
        for (f in mOrder) {
            val fo = mFacesObj.getJSONObject(f)
            val bo = mBases.getJSONObject(f)
            val normal = mNormals.getJSONObject(f).toVec3()
            val right = bo.getJSONObject("right").toVec3()
            val up = bo.getJSONObject("up").toVec3()
            val polys2D = fo.getJSONArray("stickerPolygons2D").toVec2PolyList()
            val polys3D = if (fo.has("stickerPolygons3D") && !fo.isNull("stickerPolygons3D")) {
                fo.getJSONArray("stickerPolygons3D").toVec3PolyList()
            } else {
                polys2D.map { poly ->
                    poly.map { pt -> normal + right * pt.x + up * pt.y }
                }
            }
            mFaces[f] = MegaFaceGeom(
                face = f,
                normal = normal,
                right = right,
                up = up,
                vertices2D = fo.getJSONArray("vertices2D").toVec2List(),
                vertices3D = fo.getJSONArray("vertices3D").toVec3List(),
                stickerPolygons2D = polys2D,
                stickerPolygons3D = polys3D,
                neighborsCW = fo.getJSONArray("neighborsCW").toStringList(),
            )
        }
        val mCentroids = m.getJSONArray("centroids").toVec3List()
        val megaData = MegaminxGeomData(mOrder, mFaces, mCentroids)

        val h = root.getJSONObject("helicopter")
        val axesObj = h.getJSONObject("edgeAxes")
        val hMoves = h.getJSONArray("moves").toStringList()
        val axes = mutableMapOf<String, Vec3>()
        for (mv in hMoves) {
            val a = axesObj.getJSONArray(mv)
            axes[mv] = Vec3(a.getDouble(0).toFloat(), a.getDouble(1).toFloat(), a.getDouble(2).toFloat())
        }
        val hFlArr = h.getJSONArray("faceletsByIndex")
        val hByIndex = (0 until hFlArr.length()).map { i ->
            val fo = hFlArr.getJSONObject(i)
            HeliFaceletGeom(
                stickerIndex = fo.getInt("stickerIndex"),
                face = fo.getString("face"),
                normal = fo.getJSONObject("normal").toVec3(),
                poly3D = fo.getJSONArray("poly3D").toVec3List(),
                poly2D = fo.getJSONArray("poly2D").toVec2List(),
                pieceIndex = fo.optInt("pieceIndex", 0),
            )
        }
        val coreArr = h.getJSONArray("coreTris")
        val coreTris = (0 until coreArr.length()).map { i ->
            val tri = coreArr.getJSONArray(i)
            Triple(tri.getJSONObject(0).toVec3(), tri.getJSONObject(1).toVec3(), tri.getJSONObject(2).toVec3())
        }
        val heliData = HeliGeomData(
            shellHalf = h.getDouble("shellHalf").toFloat(),
            edgeAxes = axes,
            moves = hMoves,
            faceletsByIndex = hByIndex,
            coreTris = coreTris,
        )

        return PuzzleGeometries(ghostData, megaData, heliData)
    }

    private fun JSONObject.toVec3() = Vec3(
        getDouble("x").toFloat(),
        getDouble("y").toFloat(),
        getDouble("z").toFloat(),
    )

    private fun JSONArray.toVec3List(): List<Vec3> =
        (0 until length()).map { getJSONObject(it).toVec3() }

    private fun JSONArray.toVec2List(): List<Vec2> =
        (0 until length()).map {
            val pair = getJSONArray(it)
            Vec2(pair.getDouble(0).toFloat(), pair.getDouble(1).toFloat())
        }

    private fun JSONArray.toVec2PolyList(): List<List<Vec2>> =
        (0 until length()).map { getJSONArray(it).toVec2List() }

    private fun JSONArray.toVec3PolyList(): List<List<Vec3>> =
        (0 until length()).map { getJSONArray(it).toVec3List() }

    private fun JSONObject.toGhostFacelet() = GhostFaceletGeom(
        stickerIndex = getInt("stickerIndex"),
        face = getString("face"),
        ix = getInt("ix"),
        iy = getInt("iy"),
        iz = getInt("iz"),
        normal = getJSONObject("normal").toVec3(),
        poly3D = getJSONArray("poly3D").toVec3List(),
        poly2D = getJSONArray("poly2D").toVec2List(),
    )

    private fun JSONArray.toStringList(): List<String> =
        (0 until length()).map { getString(it) }

    private fun JSONArray.toIntArray(): IntArray =
        IntArray(length()) { getInt(it) }
}
