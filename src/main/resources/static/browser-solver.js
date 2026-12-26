// Static demo only. Emit the board's assignment and rollback events locally.
function solveQueens(n, pins = {}, order = 'fewest') {
  const start = performance.now();
  const moves = [];
  let nodes = 0;
  let backtracks = 0;
  function emit(type, data) {
    moves.push({ type, data, nodesExplored: nodes, backtracks,
      elapsedTimeMs: Math.round(performance.now() - start) });
  }

  // A domain is a bit set of available columns. Null marks an assigned row.
  let limited = false;
  function search(domains, depth) {
    if (moves.length >= 30000) { limited = true; return false; }
    if (depth === n) return true;
    let row = -1;
    let least = n + 1;
    for (let i = 0; i < n; i++) {
      if (domains[i] === null) continue;
      let count = 0;
      for (let bits = domains[i]; bits; bits &= bits - 1) count++;
      if (!count) return false;
      if (count < least && (order === 'fewest' || row === -1)) {
        row = i;
        least = count;
      }
    }
    const variable = 'Q' + row;
    for (let options = domains[row]; options; options &= options - 1) {
      const bit = options & -options;
      const value = 31 - Math.clz32(bit);
      nodes++;
      emit('VALUE_ASSIGNED', { variable, value, depth });
      const next = domains.map((mask, other) => {
        if (other === row || mask === null) return null;
        const distance = Math.abs(other - row);
        return mask & ~(bit | (bit << distance) | (bit >>> distance));
      });
      if (search(next, depth + 1)) return true;
      if (limited) return false;
      backtracks++;
      emit('BACKTRACK', { variable, depth });
    }
    return false;
  }

  const domains = Array.from({length:n}, (_,i)=>pins[i] === undefined ? (1 << n)-1 : 1 << pins[i]);
  const satisfiable = search(domains, 0);
  emit('COMPLETED', { satisfiable, limited });
  return moves;
}
