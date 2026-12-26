"""Refresh the Winter 2027 snapshot with Python 3 and lxml. Optional cached HTML directory."""
from pathlib import Path
import datetime as dt, json,re,sys,urllib.request
from lxml import html
courses = []
for code in ('ift-1005 ift-1015 ift-1025 ift-1065 ift-1215 ift-1575 ift-2015 ift-2105 ift-2125 ift-2255 ift-2425 ift-2905 ift-3155 ift-3225 ift-3395 mat-1400 mat-1720 mat-1978 stt-1700').split():
    url='https://admission.umontreal.ca/cours-et-horaires/cours/'+code+'/'
    page=(Path(sys.argv[1])/code).read_text() if len(sys.argv)>1 else urllib.request.urlopen(url,timeout=30).read().decode()
    doc=html.fromstring(page)
    credits=float(re.search(r'"numberOfCredits": "([0-9.]+)"',page)[1])
    req=re.search(r'"coursePrerequisites": "([^"]+)"',page)
    sections={}
    for title in doc.xpath('//section[h3[normalize-space()="Hiver 2027"]]//h4'):
        key=title.text.strip().split()[-1]
        meetings=[]
        for tr in title.getnext().xpath('.//tbody/tr'):
            day=['Lun','Mar','Mer','Jeu','Ven','Sam','Dim'].index(tr.xpath('.//span[@class="jour_cours"]/text()')[0].strip())
            t=' '.join(tr.text_content().split())
            start,end=[int(h)*60+int(m) for h,m in re.findall(r'(\d+) h (\d+)',t)]
            first,last=[dt.datetime.strptime(v,'%d/%m/%Y').date() for v in re.findall(r'\d+/\d+/\d+',t)]
            assert first.year==last.year==2027 and start<end
            dates=[d.isoformat() for i in range((last-first).days+1) if (d:=first+dt.timedelta(days=i)).weekday()==day]
            assert dates
            meetings.append(dict(day=day,start=start,end=end+1,dates=dates))
        assert meetings and key not in sections
        sections[key]=meetings
    assert sections and all(key[0] in sections for key in sections)
    courses.append(dict(code=code.upper().replace('-',' '),name=doc.xpath('//h1')[0].text_content().strip(),url=url,credits=credits,requirements=req[1] if req else "",sections=sections))
Path(__file__).with_name('winter.json').write_text(json.dumps(courses,ensure_ascii=False,indent=1)+'\n')
