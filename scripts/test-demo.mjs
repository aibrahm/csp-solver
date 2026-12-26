import assert from "node:assert/strict";
import {readFileSync} from "node:fs";
import {runInNewContext} from "node:vm";

function load(file, fn) {
  const path = new URL("../src/main/resources/static/"+file+".js", import.meta.url);
  return runInNewContext(readFileSync(path,"utf8")+"\n"+fn, {performance});
}
const queens = load("browser-solver","solveQueens");
const colour = load("puzzles","colourGraph");
assert.equal(queens(3).at(-1).data.satisfiable,false);
assert.equal(queens(8,{0:0,1:1}).at(-1).data.satisfiable,false);
for (const strategy of ["fewest","rows"]) {
  const trace=queens(8,{0:0},strategy);
  const board=new Map();
  for(const {type,data} of trace) {
    if(type==="VALUE_ASSIGNED") board.set(Number(data.variable.slice(1)),data.value);
    if(type==="BACKTRACK") board.delete(Number(data.variable.slice(1)));
  }
  assert.equal(board.size,8);
  assert.equal(board.get(0),0);
  for (const [r,c] of board) for(const [i,j] of board) if(i!==r){
    assert.notEqual(c,j);
    assert.notEqual(Math.abs(c-j),Math.abs(i-r));
  }
}
const triangle=[[1,2],[0,2],[0,1]];
assert.equal(colour(triangle,[0,0,0],[1,2]),null);
assert.equal(new Set(colour(triangle,[1,0,0],[1,2,3])).size,3);
assert.equal(colour(triangle,[1,1,0],[1,2,3]),null);

// The six selectable conflicts used by the quantum scheduling experiment.
for(let mask=0;mask<64;mask++){
  const adj=Array.from({length:6},()=>[]);
  [[0,1],[1,2],[2,3],[3,4],[4,5],[0,2]].forEach(([a,b],i)=>{
    if(mask&(1<<i)){adj[a].push(b);adj[b].push(a);}
  });
  const result=colour(adj,[1,0,0,0,0,0],[1,2]);
  assert.equal(result===null,(mask&35)===35);
  if(result){
    assert.equal(result[0],1);
    assert.ok(adj.every((list,i)=>list.every(j=>result[i]!==result[j])));
  }
}
