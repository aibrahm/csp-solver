(function () {
  "use strict";
  if (!document.getElementById("board")) return;

  var boardEl = document.getElementById("board");
  var ranksEl = document.getElementById("ranks");
  var filesEl = document.getElementById("files");
  var captionEl = document.getElementById("caption");
  var nInput = document.getElementById("nInput");
  var speedSel = document.getElementById("speed");
  var solveBtn = document.getElementById("solveBtn");
  var statusText = document.getElementById("statusText");
  var mNodes = document.getElementById("mNodes");
  var mBacktracks = document.getElementById("mBacktracks");
  var mElapsed = document.getElementById("mElapsed");
  var mPlaced = document.getElementById("mPlaced");
  var feedEl = document.getElementById("feed");

  var FEED_MAX = 8;
  var FILE_NAMES = "abcdefghijklmnopqrstuvwxyz";
  var n = 8;
  var squares = [];        // squares[row][col] -> element
  var renderedCols = [];   // renderedCols[row] -> col currently drawn, or -1
  var queens = [];         // queens[row] -> desired col, or -1 (from event stream)
  var counters = { nodes: 0, backtracks: 0, elapsed: 0 };
  var feedLines = [];
  var queue = [];          // paced event queue
  var running = false;
  var paused = false;
  var frame = 0;
  var lastTime = 0;
  var credit = 0;

  var pins = {}, traces = [], selected = 0, cursor = 0;
  var experiment = document.getElementById("experiments");
  function playback(active) {
    running = active;
    paused = false;
    nInput.disabled = active;
    solveBtn.textContent = active ? "Pause" : "Solve";
    credit = 0;
    lastTime = 0;
  }
  var subscription = null;

  function setStatus(cls, text) {
    statusText.className = cls;
    statusText.textContent = text;
  }

  function fileName(c) {
    return c < FILE_NAMES.length ? FILE_NAMES.charAt(c) : String(c);
  }

  function buildBoard(size) {
    n = size;
    boardEl.innerHTML = "";
    boardEl.classList.remove("solved", "failed");
    boardEl.style.gridTemplateColumns = "repeat(" + n + ", 1fr)";
    boardEl.style.gridTemplateRows = "repeat(" + n + ", 1fr)";
    ranksEl.innerHTML = "";
    ranksEl.style.gridTemplateRows = "repeat(" + n + ", 1fr)";
    filesEl.innerHTML = "";
    filesEl.style.display = "grid";
    filesEl.style.gridTemplateColumns = "repeat(" + n + ", 1fr)";
    squares = [];
    renderedCols = [];
    queens = [];
    var showCoords = n <= 20;
    for (var r = 0; r < n; r++) {
      squares.push([]);
      renderedCols.push(-1);
      queens.push(-1);
      var rank = document.createElement("span");
      rank.textContent = showCoords ? String(n - r) : "";
      ranksEl.appendChild(rank);
      for (var c = 0; c < n; c++) {
        var sq = document.createElement("div");
        sq.className = "sq " + ((r + c) % 2 === 0 ? "l" : "d");
        var g = document.createElement("span");
        g.className = "glyph";
        g.textContent = "♛";
        sq.appendChild(g);
        if (localSearch) makePin(sq,r,c);
        boardEl.appendChild(sq);
        squares[r].push(sq);
      }
    }
    for (var f = 0; f < n; f++) {
      var fl = document.createElement("span");
      fl.textContent = showCoords ? fileName(f) : "";
      filesEl.appendChild(fl);
    }
  }

  function rowOf(name) {
    // Variables are named Q0..Q{n-1}, one per row.
    return name && name.charAt(0) === "Q" ? parseInt(name.slice(1), 10) : NaN;
  }

  function pushFeed(cls, text) {
    feedLines.push({ cls: cls, text: text });
    if (feedLines.length > FEED_MAX) feedLines.shift();
  }

  function applyEvent(m) {
    counters.nodes = m.nodesExplored;
    counters.backtracks = m.backtracks;
    counters.elapsed = m.elapsedTimeMs;
    var d = m.data || {};
    switch (m.type) {
      case "STARTED":
        pushFeed("", "Search started: " + d.numVariables + " variables, " + d.numConstraints + " constraints");
        break;
      case "VALUE_ASSIGNED": {
        var r = rowOf(d.variable);
        var col = parseInt(d.value, 10);
        if (!isNaN(r)) queens[r] = col;
        pushFeed("assign", (isNaN(r) ? d.variable : "Q" + r) + " → <b>" + fileName(col) + (isNaN(r) ? "" : (n - r)) + "</b> (depth " + d.depth + ")");
        break;
      }
      case "BACKTRACK": {
        var rb = rowOf(d.variable);
        if (!isNaN(rb)) queens[rb] = -1;
        pushFeed("bt", "Undo " + d.variable + " — no legal continuation");
        break;
      }
      case "PROGRESS":
        // Authoritative snapshot of the partial assignment at this point in the stream.
        if (d.assignments) {
          for (var i = 0; i < n; i++) queens[i] = -1;
          Object.keys(d.assignments).forEach(function (k) {
            var rr = rowOf(k);
            if (!isNaN(rr)) queens[rr] = parseInt(d.assignments[k], 10);
          });
        }
        break;
      case "SOLUTION_FOUND":
        pushFeed("sol", "Solution " + d.solutionNumber + " found");
        break;
      case "COMPLETED":
        playback(false);
        if (d.limited) {
          setStatus("bad","Search limit");
          captionEl.textContent = "Stopped at 30,000 moves. Try a smaller board.";
        } else if (d.satisfiable) {
          boardEl.classList.add("solved");
          setStatus("ok", "Solved");
          captionEl.textContent = "";
          pushFeed("sol", "Completed: satisfiable in " + m.elapsedTimeMs + " ms");
        } else {
          boardEl.classList.add("failed");
          setStatus("bad", "No solution");
          captionEl.textContent = "No solution for this board and its fixed queens.";
          pushFeed("bt", "Completed: unsatisfiable");
        }
        solveBtn.disabled = false;
        break;
    }
  }

  function render() {
    for (var r = 0; r < n; r++) {
      if (renderedCols[r] !== queens[r]) {
        if (renderedCols[r] >= 0) squares[r][renderedCols[r]].classList.remove("q");
        if (queens[r] >= 0) squares[r][queens[r]].classList.add("q");
        renderedCols[r] = queens[r];
      }
    }
    if (localSearch) {
      const placed = queens.map((v,i)=>pins[i] ?? v);
      const forbidden = new Set(), diagonals = new Set(), sums = new Set();
      placed.forEach((v,i)=>{if(v>=0){forbidden.add(v);diagonals.add(i-v);sums.add(i+v);}});
      squares.forEach((row,r)=>row.forEach((cell,c)=>{
        cell.classList.toggle("blocked",placed[r]<0 && (forbidden.has(c)||diagonals.has(r-c)||sums.has(r+c)));
      }));
      if (traces.length) {
        document.querySelectorAll("#compare canvas").forEach((canvas,i)=>drawPreview(canvas,traces[i]));
        const slider = document.getElementById("seek");
        slider.value = cursor;
        document.getElementById("move").textContent = "Move " + cursor + " of " + slider.max;
      }
    }
    mNodes.textContent = counters.nodes.toLocaleString();
    mBacktracks.textContent = counters.backtracks.toLocaleString();
    mElapsed.textContent = counters.elapsed.toLocaleString();
    var placed = 0;
    for (var i = 0; i < n; i++) if (queens[i] >= 0) placed++;
    mPlaced.textContent = placed + " / " + n;
    feedEl.innerHTML = feedLines.map(function (l) {
      return '<div class="' + l.cls + '">' + l.text + "</div>";
    }).join("");
    feedEl.scrollTop = feedEl.scrollHeight;
  }

  function schedule() {
    if (!frame && !paused && (localSearch ? cursor < queue.length : queue.length)) frame = requestAnimationFrame(tick);
  }

  function tick(now) {
    frame = 0;
    if (paused || !queue.length) return;
    // Pace moves by elapsed time, including on high refresh rate screens.
    var rate = Number(speedSel.value);
    var delta = lastTime ? Math.min(100, now - lastTime) : 0;
    lastTime = now;
    credit = rate ? credit + rate * delta / 1000 : queue.length;
    if (credit >= 1) {
      while ((localSearch ? cursor < queue.length : queue.length) && credit >= 1) {
        var m = localSearch ? queue[cursor++] : queue.shift();
        applyEvent(m);
        if (m.type === "VALUE_ASSIGNED" || m.type === "BACKTRACK") credit--;
      }
      render();
    }
    if (!queue.length) lastTime = credit = 0;
    schedule();
  }

  var localSearch = typeof solveQueens === "function";
  if (localSearch) {
    setStatus("", "Ready");
    solveBtn.disabled = false;
  } else {
    var brokerURL = (location.protocol === "https:" ? "wss://" : "ws://") + location.host + "/ws/solver";
    var client = new StompJs.Client({ brokerURL: brokerURL, reconnectDelay: 2000 });

    client.onConnect = function () {
      setStatus("", "Ready");
      solveBtn.disabled = false;
    };
    client.onWebSocketClose = function () {
      queue = [];
      playback(false);
      setStatus("bad", "Disconnected; retrying…");
      solveBtn.disabled = true;
    };
    client.activate();
  }

  solveBtn.addEventListener("click", function () {
    if (running) {
      paused = !paused;
      solveBtn.textContent = paused ? "Resume" : "Pause";
      setStatus("live", paused ? "Paused" : "Searching…");
      lastTime = 0;
      schedule();
      return;
    }
    var size = Math.min(30, Math.max(1, parseInt(nInput.value, 10) || 8));
    nInput.value = size;
    buildBoard(size);
    counters = { nodes: 0, backtracks: 0, elapsed: 0 };
    feedLines = [];
    queue = [];
    render();
    document.querySelector(".metrics").hidden = false;
    playback(true);
    setStatus("live", "Searching…");
    captionEl.textContent = "";

    if (localSearch) {
      traces = [solveQueens(size,pins), solveQueens(size,pins,"rows")];
      compare();
      replay(0,0,false);
      schedule();
      return;
    }
    if (subscription) subscription.unsubscribe();
    var sessionId = "viz-" + Math.random().toString(36).slice(2, 10);
    subscription = client.subscribe("/topic/solver/" + sessionId, function (frame) {
      queue.push(JSON.parse(frame.body));
      schedule();
    });
    // Give the broker a beat to register the subscription before the solve starts.
    setTimeout(function () {
      client.publish({
        destination: "/app/solve",
        body: JSON.stringify({ sessionId: sessionId, n: size, timeoutMs: 60000 })
      });
    }, 120);
  });

  function makePin(cell,r,c) {
    cell.setAttribute("role","button");
    cell.setAttribute("aria-label","Fix queen " + fileName(c) + (n-r));
    cell.setAttribute("aria-pressed",String(pins[r] === c));
    cell.tabIndex = r === 0 && c === 0 ? 0 : -1;
    cell.onfocus = () => {
      const last = boardEl.querySelector('[tabindex="0"]');
      if (last) last.tabIndex = -1;
      cell.tabIndex = 0;
    };
    cell.classList.toggle("pinned",pins[r] === c);
    cell.onkeydown = e => {
      const moves = {ArrowUp:[-1,0], ArrowDown:[1,0], ArrowLeft:[0,-1], ArrowRight:[0,1]};
      const delta = moves[e.key];
      if (delta) {
        e.preventDefault();
        squares[r+delta[0]]?.[c+delta[1]]?.focus();
        return;
      }
      if (e.key === "Enter" || e.key === " ") { e.preventDefault(); cell.click(); }
    };
    cell.onclick = () => {
      if (running && !paused) return;
      playback(false);
      if (pins[r] === c) delete pins[r]; else pins[r] = c;
      previewBoard(n,pins);
      render();
      squares[r][c].focus({preventScroll:true});
    };
  }

  // Advance both previews by the same number of events, even when their
  // solutions differ in length. Rebuild only on a backwards seek.
  function drawPreview(canvas, trace) {
    const size = 160/n;
    const ctx=canvas.getContext("2d");
    if (!canvas.positions || canvas.step > cursor) {
      canvas.positions=Array(n).fill(-1);
      canvas.step=0;
    }
    while (canvas.step<Math.min(trace.length,cursor)) {
      const event=trace[canvas.step++];
      if (event.data.variable) canvas.positions[rowOf(event.data.variable)]=event.type==="BACKTRACK"?-1:event.data.value;
    }
    const style=getComputedStyle(boardEl);
    ctx.clearRect(0,0,160,160);
    ctx.fillStyle=style.color;
    for(let r=0;r<n;r++) {
      for(let c=0;c<n;c++){
        ctx.globalAlpha=(r+c)%2?.16:.04;
        ctx.fillRect(c*size,r*size,size,size);
      }
      const col=pins[r] ?? canvas.positions[r];
      if(col>=0){
        ctx.globalAlpha=1;
        ctx.beginPath();
        ctx.arc((col+.5)*size,(r+.5)*size,size*.33,0,Math.PI*2);
        ctx.fill();
      }
    }
  }

  function compare() {
    experiment.innerHTML = '<div id="compare"></div><label id="history"><span id="move"></span><input type="range" min="0" id="seek"></label>';
    traces.forEach((trace,i)=>{
      const last = trace[trace.length-1];
      const column = document.createElement("div");
      const button = document.createElement("button");
      button.textContent = i ? "Row by row" : "Fewest choices";
      button.onclick = ()=>replay(i,Math.min(cursor,trace.length),true);
      const total = document.createElement("small");
      total.textContent = last.nodesExplored+" nodes, "+last.backtracks+" undos"+(last.data.limited?" (limit)":"");
      const canvas=document.createElement("canvas");
      canvas.width=canvas.height=160;
      canvas.setAttribute("aria-hidden","true");
      button.append(canvas);
      column.append(button,total);
      document.getElementById("compare").append(column);
    });
    document.getElementById("seek").oninput = e=>replay(selected,Number(e.target.value),true);
  }

  function replay(index,position,hold) {
    selected=index;
    queue=traces[index];
    cursor=0;
    document.querySelectorAll("#compare button").forEach((button,i)=>button.setAttribute("aria-pressed",String(index===i)));
    document.getElementById("seek").max=queue.length;
    queens.fill(-1);
    counters={nodes:0,backtracks:0,elapsed:0};
    feedLines=[];
    boardEl.classList.remove("solved","failed");
    captionEl.textContent="Dots mark squares under attack.";
    playback(true);
    if (hold) {
      paused=true;
      solveBtn.textContent="Resume";
      setStatus("live","Paused");
    }
    while(cursor<position) applyEvent(queue[cursor++]);
    render();
  }

  function previewBoard(size, fixed = {}) {
    pins = fixed; traces = []; queue = []; experiment.replaceChildren();
    buildBoard(size);
    document.querySelector(".metrics").hidden = true;
    feedEl.replaceChildren();
    captionEl.textContent = "Place one queen in each row without sharing a column or diagonal.";
    if (localSearch) captionEl.textContent = "Fix a queen by selecting a square. Dots show attacks.";
    if (!solveBtn.disabled) setStatus("", "Ready");
  }
  nInput.addEventListener("input", function () {
    if (!running && nInput.validity.valid && nInput.value && nInput.valueAsNumber !== n) {
      previewBoard(nInput.valueAsNumber);
    }
  });
  previewBoard(8);
  render();
})();
