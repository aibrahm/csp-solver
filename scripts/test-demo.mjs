import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { runInNewContext } from 'node:vm';
import { test } from 'node:test';

const source = readFileSync(new URL('../src/main/resources/static/browser-solver.js', import.meta.url), 'utf8');
const solve = runInNewContext(source + '\nsolveQueens', { performance });
test('every board size produces valid placements and balanced rollbacks', () => {
  for (let n = 1; n <= 30; n++) {
    const board = new Map();
    const moves = solve(n);
    for (const { type, data } of moves) {
      if (type === 'COMPLETED') continue;
      const row = Number(data.variable.slice(1));
      if (type === 'BACKTRACK') {
        assert.ok(board.delete(row));
        continue;
      }
      assert.equal(type, 'VALUE_ASSIGNED');
      assert.ok(row >= 0 && row < n && !board.has(row));
      assert.ok(data.value >= 0 && data.value < n);
      for (const [r, c] of board) {
        assert.notEqual(c, data.value);
        assert.notEqual(Math.abs(c - data.value), Math.abs(r - row));
      }
      board.set(row, data.value);
    }
    const possible = n !== 2 && n !== 3;
    assert.equal(moves.at(-1).type, 'COMPLETED');
    assert.equal(moves.at(-1).data.satisfiable, possible);
    assert.equal(board.size, possible ? n : 0);
  }
});
