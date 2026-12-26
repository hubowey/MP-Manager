
/*
 * Dex-Editor-Android an Advanced Dex Editor for Android
 * Copyright 2024, developer-krushna
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are
 * met:
 *
 *     * Redistributions of source code must retain the above copyright
 * notice, this list of conditions and the following disclaimer.
 *     * Redistributions in binary form must reproduce the above
 * copyright notice, this list of conditions and the following disclaimer
 * in the documentation and/or other materials provided with the
 * distribution.
 *     * Neither the name of developer-krushna nor the names of its
 * contributors may be used to endorse or promote products derived from
 * this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
 * "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
 * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
 * A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
 * OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
 * LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
 * THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.


 *     Please contact Krushna by email mt.modder.hub@gmail.com if you need
 *     additional information or have any questions
 */


package modder.hub.dexeditor.GraphDot;
import java.io.BufferedReader;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/*
Author @developer-krushna
Special thanks to @Timscriptov for enhancing and fixing some parts of the codes

*/
public class DrawFlowDiagram {
	/** Hard cap so a generated class cannot produce a diagram the WebView chokes on. */
	private static final int MAX_CLASS_GRAPH_NODES = 150;
	private static final Pattern INVOKE_TARGET = Pattern.compile("(L[^;\\s]+;)->([^\\s,]+)");
	/** Android entry points: they are never called from inside the class but are still live. */
	private static final Set<String> ENTRY_METHODS = new HashSet<>(Arrays.asList(
			"onCreate", "onStart", "onResume", "onPause", "onStop", "onDestroy", "onRestart",
			"onAttach", "onDetach", "onCreateView", "onViewCreated", "onActivityCreated",
			"onSaveInstanceState", "onNewIntent", "onBackPressed", "onOptionsItemSelected",
			"onMenuItemClick", "onClick", "onLongClick", "onItemClick", "onItemSelected",
			"onCheckedChanged", "onTextChanged", "onQueryTextSubmit", "onQueryTextChange",
			"onNavigationItemSelected", "onEditorAction", "onActivityResult", "onRequestPermissionsResult",
			"onBindViewHolder", "onCreateViewHolder", "onBind", "onStartCommand", "onHandleIntent",
			"onReceive", "doInBackground", "onPostExecute", "onPreExecute", "handleMessage",
			"main", "run", "call",
			// Constructors are invoked from the outside by definition.
			"<init>", "<clinit>"));

	private final String smaliFilePath;
    private final String[] methodsToDraw;
    private final ClassInSmali classInSmali;
	private String curMethodName;
	private final Map<String, Integer> methodStartLines = new LinkedHashMap<>();
	/**
	 * Raw smali lines per method. Method only keeps the control flow instructions
	 * (goto / if- / return / labels), so invoke-* is not reachable through
	 * Method.getInstructions() and the class graph needs its own copy.
	 */
	private final Map<String, List<String>> methodRawIns = new LinkedHashMap<>();
	/** Real instruction count per method, for the node label. */
	private final Map<String, Integer> methodInsCount = new LinkedHashMap<>();
	private int fallbackLineSeed = 1000000;

	public DrawFlowDiagram(String smaliFilePath, String[] methodsToDraw) {
		this.smaliFilePath = smaliFilePath;
        this.methodsToDraw = methodsToDraw;
        this.classInSmali = new ClassInSmali();
		this.curMethodName = null;
	}

	public void run() {
		parseClassInSmali();
		draw();
	}

	/**
	 * Parse only, without rendering a diagram per method. The class level graph needs
	 * the parsed instructions but not the per-method DOT strings.
	 */
	public void parse() {
		parseClassInSmali();
	}

	public ClassInSmali getClassInSmali() {
		return classInSmali;
	}

	public void parseClassInSmali() {
		try  {

			BufferedReader smaliFile = new BufferedReader(new FileReader(smaliFilePath));
			String line;
			int lineIndex = 0;
			while ((line = smaliFile.readLine()) != null) {
				String trimLine = line.trim();
				if (!trimLine.isEmpty()) {
					String[] splitLine = trimLine.split(" ");
					if (".class".equals(splitLine[0])) {
						classInSmali.setClassName(splitLine[splitLine.length - 1]);
					} else if (".method".equals(splitLine[0])) {
						curMethodName = splitLine[splitLine.length - 1];
						if (methodsToDraw == null || containsMethod(curMethodName)) {
							classInSmali.addMethod(curMethodName);
							methodStartLines.put(curMethodName, lineIndex + 1);
						} else {
							curMethodName = null;
						}
					} else if (".end method".equals(trimLine)) {
						// Compare the whole line: splitLine[0] is just ".end", which never
						// matched, so ".end method" was counted as an instruction.
						curMethodName = null;
					} else {
						addMethodIns(trimLine, lineIndex + 1);
					}
				}
				lineIndex++;
			}
		} catch (Exception e) {
			e.printStackTrace();
		}
	}

	private boolean containsMethod(String methodName) {
		if (methodsToDraw != null) {
			for (String method : methodsToDraw) {
				if (method.equals(methodName)) {
					return true;
				}
				int paren = methodName.indexOf('(');
				if (paren > 0 && method.equals(methodName.substring(0, paren))) {
					return true;
				}
			}
		}
		return false;
	}

	private void addMethodIns(String trimLine, int lineIndex) {
		if (curMethodName == null) {
			return;
		}
		classInSmali.addMethodIns(curMethodName, trimLine, lineIndex);
		List<String> rawIns = methodRawIns.get(curMethodName);
		if (rawIns == null) {
			rawIns = new ArrayList<>();
			methodRawIns.put(curMethodName, rawIns);
		}
		rawIns.add(trimLine);
		// ".locals", ".line", ".param" are directives and ":cond_0" is a label:
		// neither is an instruction, so they are left out of the count.
		if (!trimLine.startsWith(".") && !trimLine.startsWith(":")) {
			Integer count = methodInsCount.get(curMethodName);
			methodInsCount.put(curMethodName, count == null ? 1 : count + 1);
		}
	}

	/**
	 * Class level call graph: one node per method, one edge per call that stays inside
	 * this class. The per-method instruction CFG answers "how does this one method run",
	 * this answers "how do the methods of the class reach each other" without drawing
	 * every instruction of every method into a single canvas.
	 *
	 * @return DOT source, or null when the class has no parsed methods.
	 */
	public String drawClassCallGraph() {
		Map<String, Method> methods = classInSmali.getMethodDict();
		if (methods.isEmpty()) {
			return null;
		}

		// Declaration order keeps the diagram stable between runs (HashMap order is not).
		List<String> ordered = new ArrayList<>(methods.keySet());
		Collections.sort(ordered, new Comparator<String>() {
			@Override
			public int compare(String left, String right) {
				int leftLine = startLineOf(left);
				int rightLine = startLineOf(right);
				if (leftLine == rightLine) {
					return left.compareTo(right);
				}
				return leftLine < rightLine ? -1 : 1;
			}
		});
		if (ordered.size() > MAX_CLASS_GRAPH_NODES) {
			ordered = new ArrayList<>(ordered.subList(0, MAX_CLASS_GRAPH_NODES));
		}
		final Set<String> drawnMethods = new HashSet<>(ordered);

		Map<String, Map<String, Integer>> callEdges = new LinkedHashMap<>();
		Set<String> calledMethods = new HashSet<>();
		for (String caller : methods.keySet()) {
			Map<String, Integer> targets = new LinkedHashMap<>();
			List<String> rawIns = methodRawIns.get(caller);
			if (rawIns != null) {
				for (String rawInsLine : rawIns) {
					String callee = resolveInternalCallee(rawInsLine, methods);
					if (callee == null) {
						continue;
					}
					// Counted for every caller, otherwise a truncated method looks dead.
					calledMethods.add(callee);
					if (!drawnMethods.contains(callee)) {
						continue;
					}
					Integer hits = targets.get(callee);
					targets.put(callee, hits == null ? 1 : hits + 1);
				}
			}
			if (drawnMethods.contains(caller) && !targets.isEmpty()) {
				callEdges.put(caller, targets);
			}
		}

		StringBuilder dotStr = new StringBuilder("digraph G{\n");
		dotStr.append("\trankdir=LR;\n");
		dotStr.append("\tgraph[fontname=monospace];\n");
		dotStr.append("\tnode[shape=record,fontname=monospace];\n");
		for (String methodName : ordered) {
			dotStr.append(getDotStrForMethodNode(methodName, !calledMethods.contains(methodName)));
		}
		if (methods.size() > ordered.size()) {
			// Say so on the canvas, otherwise a truncated class looks like it has no more methods.
			dotStr.append("\tnode_truncated [shape=note,style=filled,fillcolor=\"#ffffff\",label=\""
					+ (methods.size() - ordered.size()) + " more methods not shown\"];\n");
		}
		for (Map.Entry<String, Map<String, Integer>> entry : callEdges.entrySet()) {
			int callerLine = startLineOf(entry.getKey());
			for (Map.Entry<String, Integer> call : entry.getValue().entrySet()) {
				int hits = call.getValue();
				dotStr.append(getDotStrForEdge(callerLine, startLineOf(call.getKey()), "gray40",
						hits > 1 ? "x" + hits : null));
			}
		}
		dotStr.append("}");
		return dotStr.toString();
	}

	/**
	 * Node ids stay in the node_&lt;line&gt; form used by the per-method diagram, so tapping a
	 * method node jumps to its .method line through the same WebView bridge.
	 */
	private String getDotStrForMethodNode(String methodName, boolean neverCalled) {
		String attributes;
		if (ENTRY_METHODS.contains(simpleMethodName(methodName))) {
			attributes = ",style=filled,fillcolor=\"#c8e6c9\",penwidth=2";
		} else if (neverCalled) {
			// Nothing in the class calls it and it is not an entry point: either dead code
			// or reached from outside through reflection.
			attributes = ",style=filled,fillcolor=\"#eeeeee\"";
		} else {
			attributes = "";
		}
		Integer insCount = methodInsCount.get(methodName);
		return "\tnode_" + startLineOf(methodName) + " [label=\"<f0>" + escapeDotLabel(methodName)
				+ "|<f1>" + (insCount == null ? 0 : insCount) + " ins\"" + attributes + "];\n";
	}

	/**
	 * Returns the in-class method an invoke-* instruction calls, or null when the call
	 * leaves this class, which keeps the class graph readable.
	 */
	private String resolveInternalCallee(String ins, Map<String, Method> methods) {
		if (ins == null || !ins.startsWith("invoke-")) {
			return null;
		}
		Matcher matcher = INVOKE_TARGET.matcher(ins);
		if (!matcher.find()) {
			return null;
		}
		String targetClass = matcher.group(1);
		if (classInSmali.className == null || !classInSmali.className.equals(targetClass)) {
			return null;
		}
		String targetMethod = matcher.group(2);
		return methods.containsKey(targetMethod) ? targetMethod : null;
	}

	private int startLineOf(String methodName) {
		Integer line = methodStartLines.get(methodName);
		if (line != null) {
			return line;
		}
		// Every parsed method records its .method line, so this is a defensive fallback
		// that still gives each method a distinct node id: a hash could collide, and two
		// methods sharing a node id would silently overwrite each other in the DOT source.
		int generated = fallbackLineSeed++;
		methodStartLines.put(methodName, generated);
		return generated;
	}

	private static String simpleMethodName(String methodName) {
		int paren = methodName.indexOf('(');
		return paren < 0 ? methodName : methodName.substring(0, paren);
	}

	private void draw() {
		for (Method method : classInSmali.getMethodDict().values()) {
			try {
				drawMethodFlowDiagram(method);
			} catch (Exception ex) {
				System.out.println("Draw method flow diagram error!\nerror message:" + ex.getMessage() + "\nmethod name:" + method.getMethodName());
			}
		}
	}

	public String drawMethodFlowDiagram(Method method) {
		StringBuilder dotStr = new StringBuilder("digraph G{\n\tstart[label=\"start\"]\n");
		// A branch is registered on both endpoints (addChild + addParent), so walking
		// children and parents emits the same edge twice and graphviz draws it twice.
		Set<String> renderedEdges = new HashSet<>();
		List<Instruction> instructions = method.getInstructions();
		for (int index = 0; index < instructions.size(); index++) {
			Instruction ins = instructions.get(index);
			if (index == 0) {
				dotStr.append("\tnode[shape=record];\n");
			}
			dotStr.append(getDotStrForNode(ins));

			if (index == 0) {
				dotStr.append("\tstart->node_").append(ins.getLineNum()).append("\n");
			} else {
				Instruction previous = instructions.get(index - 1);
				String edgeColor = "black";
				String edgeLabel = null;
				String lastInsType = previous.getType();
				if (lastInsType.equals(InstructionType.CON_JUMP)) {
					// The instruction after a conditional jump is the not-taken branch.
					edgeColor = "red";
					edgeLabel = "false";
				} else if (lastInsType.equals(InstructionType.GOTO) || lastInsType.equals(InstructionType.RETURN)) {
					edgeColor = "white";
				}
				dotStr.append(getDotStrForEdge(previous.getLineNum(), ins.getLineNum(), edgeColor, edgeLabel));
			}

			// Jump edges are emitted for every node: the first instruction of a method can
			// be the branch itself, and skipping index 0 silently lost that target.
			// Children are the single source of truth, parents would only repeat them.
			for (Instruction child : ins.getChildrenAll()) {
				if (ins.getType().equals(InstructionType.CON_JUMP)) {
					appendEdgeOnce(dotStr, renderedEdges, ins.getLineNum(), child.getLineNum(), "green", "true");
				} else if (ins.getType().equals(InstructionType.GOTO)) {
					appendEdgeOnce(dotStr, renderedEdges, ins.getLineNum(), child.getLineNum(), "orange", "goto");
				}
			}
		}
		dotStr.append("}");

		return dotStr.toString();

	}

	private String getDotStrForEdge(int fromLineNum, int toLineNum, String edgeColor) {
		return getDotStrForEdge(fromLineNum, toLineNum, edgeColor, null);
	}

	/** Appends an edge only the first time that exact edge and style is seen. */
	private void appendEdgeOnce(StringBuilder dotStr, Set<String> renderedEdges,
			int fromLineNum, int toLineNum, String edgeColor, String edgeLabel) {
		String key = fromLineNum + "->" + toLineNum + "#" + edgeColor;
		if (!renderedEdges.add(key)) {
			return;
		}
		dotStr.append(getDotStrForEdge(fromLineNum, toLineNum, edgeColor, edgeLabel));
	}

	/**
	 * Branch labels make the conditional paths readable: "true" is the jump target,
	 * "false" is the fall-through, "goto" marks an unconditional jump.
	 */
	private String getDotStrForEdge(int fromLineNum, int toLineNum, String edgeColor, String edgeLabel) {
		String attributes = (edgeLabel == null || edgeLabel.isEmpty())
				? ""
				: "[label=\"" + escapeDotLabel(edgeLabel) + "\" fontcolor=" + edgeColor + "]";
		return "\tedge[color=" + edgeColor + "]\n" +
		"\tnode_" + fromLineNum + "->node_" + toLineNum + attributes + "\n" +
		"\tedge[color=black]\n";
	}

	private String getDotStrForNode(Instruction instruction) {
		String ins = instruction.getIns();
		String attributes = "";
		if (ins.startsWith("return")) {
			attributes = ",style=filled,fillcolor=yellow";
		} else if (ins.startsWith("throw")) {
			attributes = ",style=filled,fillcolor=\"#ffcdd2\"";
		}
		return "\tnode_" + instruction.getLineNum() + " [label=\"<f0>" + instruction.getLineNum()
				+ "|<f1>" + escapeDotLabel(ins) + "\"" + attributes + "];\n";
	}

	/**
	 * Smali instructions are full of quotes, pipes, braces and angle brackets. Left
	 * raw they end the DOT string early or are read as record field separators, so
	 * the whole diagram fails to parse. Escape every label character that means
	 * something to Graphviz.
	 */
	private static String escapeDotLabel(String text) {
		StringBuilder escaped = new StringBuilder(text.length() + 8);
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			switch (c) {
				case '\\': escaped.append("\\\\"); break;
				case '"': escaped.append("\\\""); break;
				case '|':
				case '{':
				case '}':
				case '<':
				case '>':
					escaped.append('\\').append(c);
					break;
				case '\n':
				case '\r':
				case '\t':
					escaped.append(' ');
					break;
				default:
					escaped.append(c);
			}
		}
		return escaped.toString();
	}
}
