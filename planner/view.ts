import {courses,plan,fromQuery,query,gapMinutes} from './planner';
const settings=fromQuery(location.search);
const {tree,answers,space}=plan(settings);
document.title=document.querySelector('h1')!.textContent='Winter 2027 at UdeM';
document.getElementById('statusText')!.textContent=answers.length+(answers.length===1?' plan':' plans');
const main=document.querySelector('main')!;
main.innerHTML='<section id="problems"><div id="plans"></div><details id="search-stats"><summary>Search details</summary><p id="rules"></p><p id="search-count"></p></details><a id="compareWalk">Edit courses and compare the quantum walk →</a></section>';
const link=document.querySelector<HTMLAnchorElement>('#compareWalk')!;
link.href='/quantum/index.html'+query(settings)+'#planner';
document.querySelector('#rules')!.textContent=settings.ids.map(i=>courses[i].code).join(', ');
document.querySelector('#search-count')!.textContent=tree.length+' vertices explored across '+space+' possible combinations.';
const wrap=document.getElementById('plans')!;
if(!answers.length) wrap.textContent='No plan fits these constraints.';
for(const [index,id] of answers.entries()){
  const panel=document.createElement('details'),summary=document.createElement('summary');
  const path=tree[id].path;
  summary.textContent='Plan '+(index+1);
  panel.append(summary);
  panel.open=index===0;
  const list=document.createElement('dl');
  panel.append(list);
  for(const o of path){
    const line=document.createElement('div');
    const label=document.createElement('dt'),name=document.createElement('span'), section=document.createElement('dd');
    name.textContent=courses.find(c=>c.code===o.code)!.name;
    label.append(o.code," ",name);
    section.textContent=o.section.length>1?o.section[0]+' + '+o.section:o.section;
    line.append(label,section);
    list.append(line);
  }
  const line=document.createElement('div');
  const label=document.createElement('dt'), duration=document.createElement('dd');
  label.textContent='Longest gap';
  const minutes=gapMinutes(path.flatMap(o=>o.meetings));
  duration.textContent=minutes && minutes%60===0 ? (minutes/60)+' h' : minutes+' min';
  line.append(label,duration);
  list.append(line);
  wrap.append(panel);
}
