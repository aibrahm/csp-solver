(function () {
  "use strict";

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
        pushFeed("bt", "Backtrack " + d.variable + " (depth " + d.depth + ")");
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
        if (d.satisfiable) {
          boardEl.classList.add("solved");
          setStatus("ok", "Solved");
          captionEl.textContent = "";
          pushFeed("sol", "Completed: satisfiable in " + m.elapsedTimeMs + " ms");
        } else {
          boardEl.classList.add("failed");
          setStatus("bad", "No solution");
          captionEl.textContent = "No arrangement of " + n + " queens exists.";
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
    if (!frame && !paused && queue.length) frame = requestAnimationFrame(tick);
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
      while (queue.length && credit >= 1) {
        var m = queue.shift();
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
      queue = solveQueens(size);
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

  function previewBoard(size) {
    buildBoard(size);
    document.querySelector(".metrics").hidden = true;
    feedEl.replaceChildren();
    captionEl.textContent = "Place one queen in each row without sharing a column or diagonal.";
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
