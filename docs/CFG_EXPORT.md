# Smali flowchart export (PNG)

Per-method control-flow graphs already exist in Dex Editor Plus. Long-press a
method and choose **View flowchart**. Then `DrawFlowDiagram` emits Graphviz DOT
that Viz.js renders inside a WebView. This adds a PNG export button to the flowchart
screen.

## How it works

Open a class in Dex Editor Plus, long-press a method, and choose **View
flowchart**. The graph tab shows a share icon in the header, next to the line
counter. Tapping it:

1. Pulls the serialized `<svg>` element out of the rendered page with
   `WebView.evaluateJavascript`.
2. Unescapes the JSON string literal returned by the WebView.
3. Rasterizes the SVG with AndroidSVG (`com.caverock:androidsvg-aar:1.4`).
4. Writes `cache/flowcharts/<class>_<method>.png`.
5. Opens the system share sheet with the image through the app FileProvider.

The page is only read, never modified. Reuse the rendered SVG rather than the DOT
source. Layout is Graphviz's job. Viz.js already produced the final geometry.
AndroidSVG is already a dependency; `ui/viewer/SvgRenderer` uses it for SVG
thumbnails.

## Image bounds

`GraphImageExporter.MAX_LONG_EDGE` is 2400 px. Scale the long edge to that cap.
Follow the aspect ratio on the short edge. Clamp each edge to at least 1 px. Give
the bitmap an opaque white background before drawing. Graph labels are dark text.
A transparent PNG would be unreadable in dark galleries and on black composites.

## Components and threading

- `GraphImageExporter` — `renderToBitmap(svgText, maxLongEdge)` parses the document,
  resolves document size (falling back to the viewBox), and computes target size.
  It renders into a `Picture` and rasterizes onto a white bitmap.
  `computeTargetSize` scales aspect-preserving to the long-edge cap.
  `unescapeJsonString` reverses the JSON escaping applied by `evaluateJavascript`.
  `safeFileName` lowercases and reduces the class name plus method title to
  `[a-z0-9._-]`, collapsing runs and capping the length.
- `fragment/GraphFragment` — wires the button and runs the render on
  `AppExecutors.io()`. It shares the result on the UI thread through
  `AppExecutors.runOnUiIfAlive`. Failures surface as a toast; a missing `<svg>`
  shows a "try again" hint.
- The cache file is exposed through the existing FileProvider
  (`${applicationId}.provider`) whose `cache-path` covers the whole cache directory.
  Send `ACTION_SEND` with `image/png`, a read-permission flag, and
  `Intent.createChooser`.

`evaluateJavascript` must run on the UI thread and calls back on the UI thread.
Move the SVG parse and rasterization to the IO executor because AndroidSVG walks
the whole document per render. Recycle the bitmap after the PNG is written.

## Tests and limits

`GraphImageExporterTest` (JVM) covers target-size math for landscape, portrait and
missing dimensions, JSON literal unescaping, and filename sanitizing. Rendering
needs a real Android graphics stack and is verified on the emulator. An exported
fixture PNG came out 2400×1860. Limits: the export is a snapshot at the default
zoom (SVG geometry is the document layout, not the viewport). The 2400 px cap
bounds memory at the cost of small labels on huge graphs. AndroidSVG does not
support every Graphviz output feature (some advanced font features).

## Reading the diagram

- Conditional edges now carry Graphviz labels: `true` is the jump target, `false`
  the fall-through, and `goto` an unconditional branch. `return` nodes stay yellow,
  `throw` nodes are light red so error exits stand out from normal returns.
- Node and edge labels are escaped before they reach DOT (`escapeDotLabel` in
  `DrawFlowDiagram`). Smali instructions contain quotes, pipes, braces and angle
  brackets; unescaped they ended the quoted label early or were read as record
  field separators, and the whole diagram failed to parse.
- Tapping a node reports its line through the `FlowchartBridge` JavaScript
  interface. `GraphFragment.jumpToSmaliLine` forwards the line to
  `DexEditorActivity.jumpToSmaliLine`, which reuses the search-result navigation so
  the editor scrolls only after it is laid out. The tapped node keeps an orange
  stroke as feedback.
- Long-pressing the export button writes `cache/flowcharts/<name>.svg` and shares it
  as `image/svg+xml`; a normal tap still exports the capped PNG described above, so
  wide methods can be zoomed without losing the 2400 px limit.

## Class call graph

The per-method diagram answers "how does this one method run". Long-press a method,
choose **Class call graph** (next to *View flowchart*) and `DrawFlowDiagram`
renders the whole class in one tab instead: one node per method, one edge per call
that stays inside the class.

- `DrawFlowDiagram.parseClassInSmali()` records the `.method` line of every method
  in `methodStartLines`. `parse()` exposes the parsing step without rendering a
  diagram per method, so the class graph does not pay for DOT strings it never
  shows.
- `drawClassCallGraph()` walks `classInSmali.getMethodDict()` in declaration order,
  resolves `invoke-virtual/static/direct/interface/super` targets with
  `resolveInternalCallee` and keeps only `Lpkg/Cls;->method(sig)` hits whose class
  is the class being edited. Calls that leave the class are dropped on purpose:
  including them turns any class that touches the framework into a hairball.
- Node ids stay `node_<line>`, where `<line>` is the `.method` line. Tapping a
  method therefore reuses the bridge built for the per-method diagram and jumps to
  its definition, and the orange tap feedback works unchanged.
- Nodes are records `<signature>|<n> ins`. Entry points (`onCreate`, `onResume`,
  `onClick`, `run`, `call`, `doInBackground`, ...) are light green and outlined;
  methods nothing in the class calls and that are not entry points are grey, which
  marks dead code or code reached only through reflection/framework callbacks.
- A call made more than once from the same caller is one edge labelled `x<n>`.
  Layout is `rankdir=LR` because call chains read left to right.

## Limits of the class graph

`MAX_CLASS_GRAPH_NODES` is 150. A class beyond that draws its first 150 methods in
declaration order and adds a note node reporting how many were skipped; without the
cap a generated class with a thousand accessors wedges the WebView, and with a
silent cap the diagram looks complete when it is not. The graph is built from the
smali file on every request; an already open tab for the same class is reused
instead of regenerated. Cancelling the progress dialog interrupts the worker, and
the tab is only added on the UI thread once the DOT string exists. An empty result
(no `.method` parsed) shows a dialog rather than an empty canvas.

`parseClassInSmali` compares the whole `.end method` line, not `splitLine[0]`: the
first token is just `.end`, so the branch never matched and `.end method` lines
were counted as instructions, inflating the per-method instruction count and any
label derived from it. `.end annotation` inside a method still ends nothing,
because the comparison is the full line.

The class graph is verified by rendering its DOT with the bundled Viz.js before
push: a sample activity with a constructor, a helper chain, a recursive method, an
entry point and an orphan method, plus a synthetic 200-method class to exercise the
cap. Both render without Graphviz errors and every node title matches
`node_(\d+)`, which is what the tap bridge greps for.

### Branch edges in the per-method diagram
Every branch registers itself on both endpoints (`addChild` + `addParent`), and the
old loop walked children and then parents, so each `true`/`goto` edge was emitted
twice and Graphviz drew it twice. Two further defects hid edges completely:
`getChildrenAbove()` only keeps jumps whose target line is *earlier* in the file,
so the target of an ordinary `if-` that continues further down was dropped, and the
first instruction of a method was appended without any jump edges at all — a method
that starts with a branch showed its condition but no target. Jump edges now come
from `getChildrenAll()` for every node, de-duplicated by `from->to#color`, so a
conditional shows both legs (`true` green to the label, `false` red to the next
instruction) and an unconditional jump shows one orange edge.
