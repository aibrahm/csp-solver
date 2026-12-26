// Both puzzles reduce to assigning different values to adjacent vertices.
function colourGraph(neighbours, fixed, colours) {
  const result = fixed.slice();
  if (fixed.some((v,i)=>v && neighbours[i].some(j=>fixed[j]===v))) return null;
  let budget = 100000;
  function visit() {
    if (--budget < 0) throw Error("Search limit reached. Add a clue and try again.");
    let next=-1, options;
    for (let i=0;i<result.length;i++) {
      if(result[i]) continue;
      const legal=colours.filter(c=>!neighbours[i].some(j=>result[j]===c));
      if(!legal.length) return false;
      if(!options || legal.length<options.length) {next=i;options=legal;}
    }
    if(next<0) return true;
    for(const c of options) {
      result[next]=c;
      if(visit()) return true;
    }
    result[next]=0;
    return false;
  }
  return visit()?result:null;
}

function showTimetable(){
  const names="ABCDEF", pairs=["AB","BC","CD","DE","EF","AC"];
  const value=new URLSearchParams(location.search).get("mask");
  let mask=value && /^\d+$/.test(value) && Number(value)<64?Number(value):31;
  document.title=document.querySelector("h1").textContent="Exam timetable";
  const main=document.querySelector("main");
  main.innerHTML='<section id="problems"><p>Six exams, two sessions. Exam A starts in the morning. Select pairs with students in common.</p><div id="conflicts" style="margin:24px 0"></div><div id="sessions" style="font-size:20px;line-height:1.8;margin-bottom:30px" aria-live="polite"></div><a style="color:var(--claret);text-underline-offset:4px" id="search">Try Grover’s algorithm →</a></section>';
  const buttons=pairs.map((pair,i)=>{
    const button=document.createElement("button");
    button.textContent=pair.split("").join("–");
    button.style.cssText="min-width:0;border:1px solid var(--claret)";
    button.onclick=()=>{mask^=1<<i;solve();};
    document.getElementById("conflicts").append(button);
    return button;
  });
  function solve(){
    const adj=Array.from(names,()=>[]);
    buttons.forEach((button,i)=>{
      const active=!!(mask&(1<<i));
      button.setAttribute("aria-pressed",String(active));
      button.style.background=active?"var(--claret)":"transparent";
      button.style.color=active?"var(--paper)":"var(--claret)";
      if(!active)return;
      const [a,b]=Array.from(pairs[i],c=>names.indexOf(c));
      adj[a].push(b);adj[b].push(a);
    });
    const result=colourGraph(adj,[1,0,0,0,0,0],[1,2]);
    const list=n=>Array.from(names).filter((_,i)=>result[i]===n).join(", ")||"none";
    document.getElementById("statusText").textContent=result?"Solved":"No solution";
    document.getElementById("sessions").innerHTML=result?"<dl><dt>Morning</dt><dd>"+list(1)+"</dd><dt>Afternoon</dt><dd>"+list(2)+"</dd></dl>":"A, B and C all conflict. They need three different sessions.";
    document.getElementById("search").href="/quantum/index.html?mask="+mask+"#search";
    history.replaceState(null,"","?mask="+mask+"#timetable");
  }
  solve();
}

function showProblem(){
  document.getElementById("puzzles").insertAdjacentHTML("beforeend",'<a href="#timetable">Timetable</a><a href="#courses">UdeM</a>');
  const nav=document.getElementById("puzzles");
  nav.hidden=false;
  nav.style.removeProperty("display");
  const mode=location.hash==="#courses"?"courses":location.hash==="#timetable"?"timetable":location.hash==="#graph"?"graph":location.hash==="#sudoku"?"sudoku":"queens";
  nav.querySelector('[href="#'+mode+'"]').setAttribute("aria-current","page");
  const switcher=document.createElement("select");
  switcher.id="puzzle-switch";
  switcher.setAttribute("aria-label","Problem");
  for(const link of nav.querySelectorAll("a")){
    switcher.add(new Option(link.textContent,link.hash));
  }
  switcher.value="#"+mode;
  switcher.onchange=()=>{location.hash=switcher.value;};
  nav.after(switcher);
  window.addEventListener("hashchange",()=>location.reload());
  if(mode==="courses"){document.querySelector("main").replaceChildren();return import("./courses.js");}
  if(mode==="timetable")return showTimetable();
  if(mode==="queens") return;
  const sudoku=mode==="sudoku";
  document.title=document.querySelector("h1").textContent=sudoku?"Sudoku":"Graph colouring";
  const main=document.querySelector("main");
  main.innerHTML='<section id="problems"><p></p><div id="puzzle"></div><button id="solveBtn">Solve</button> <button id="reset">Reset</button></section>';
  const puzzle=document.getElementById("puzzle"), status=document.getElementById("statusText");
  status.textContent="Ready";
  main.querySelector("p").textContent=sudoku?"Fill any blank squares, then solve.":"Tap a vertex to fix its colour. Neighbours must differ.";
  document.getElementById("reset").onclick=()=>location.reload();
  const seed=sudoku?Array.from("530070000600195000098000060800060003400803001700020006060000280000419005000080079",Number):[1,0,0,0,0,0,0];
  const values=seed.slice(), colours=sudoku?[1,2,3,4,5,6,7,8,9]:[1,2,3];
  const box=i=>3*Math.floor(i/27)+Math.floor(i%9/3);
  const neighbours=seed.map((_,i)=>seed.flatMap((_,j)=>{
    const joined=sudoku? Math.floor(i/9)===Math.floor(j/9)||i%9===j%9||box(i)===box(j)
      : i===6||j===6||[1,5].includes(Math.abs(i-j));
    return i!==j && joined?[j]:[];
  }));
  function draw(board){
    if(sudoku){
      puzzle.replaceChildren(...board.map((v,i)=>{
        const field=document.createElement("input");
        field.setAttribute("aria-label","Row "+(Math.floor(i/9)+1)+" column "+(i%9+1));
        field.inputMode="numeric";field.maxLength=1;field.readOnly=!!seed[i];field.value=v||"";
        field.oninput=()=>{
          field.value=field.value.replace(/[^1-9]/g,"");
          values[i]=Number(field.value);
          Array.from(puzzle.children).forEach((el,j)=>el.value=values[j]||"");
          status.textContent="Ready";
        };
        return field;
      }));
      return;
    }
    const points=board.map((_,i)=>i===6?[180,156]:[180+130*Math.cos(i*Math.PI/3),156+130*Math.sin(i*Math.PI/3)]);
    const palette=["var(--paper)","var(--claret)","var(--teal)","#b17721"];
    const edges=neighbours.map((list,i)=>list.filter(j=>j>i).map(j=>
      '<line x1="'+points[i][0]+'" y1="'+points[i][1]+'" x2="'+points[j][0]+'" y2="'+points[j][1]+'" stroke="var(--muted)"/>').join("")).join("");
    puzzle.innerHTML='<svg viewBox="0 0 360 312">'+edges+points.map(([x,y],i)=>
      '<circle role="button" tabindex="0" aria-label="Vertex '+(i+1)+', colour '+board[i]+'" cx="'+x+'" cy="'+y+'" r="20" fill="'+palette[board[i]]+'" stroke="var(--ink)" stroke-width="'+(values[i]?3:1)+'"/><text x="'+x+'" y="'+(y+5)+'" text-anchor="middle" pointer-events="none" fill="var(--paper)">'+(board[i]||"")+'</text>').join("")+'</svg>';
    puzzle.querySelectorAll("circle").forEach((el,i)=>{
      el.onclick=()=>{values[i]=(values[i]+1)%4;status.textContent="Ready";draw(values);puzzle.querySelectorAll("circle")[i].focus();};
      el.onkeydown=e=>{if(e.key==="Enter"||e.key===" "){e.preventDefault();el.onclick();}};
    });
  }
  draw(values);
  document.getElementById("solveBtn").onclick=()=>{
    try {
      const answer=colourGraph(neighbours,values,colours);
      status.textContent=answer?"Solved":"No solution";
      draw(answer||values);
    } catch(e){status.textContent=e.message;}
  };
}
if(typeof document!=="undefined") showProblem();
