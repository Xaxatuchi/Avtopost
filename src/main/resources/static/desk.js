'use strict';
const $=q=>document.querySelector(q);
const page=document.body.dataset;
const id=Number(page.id||0);
const url='/api/incidents/'+id;
let state='', revision=Number(page.revision), last=Number(page.last), busy=false;
function notice(message,link){
  $('#noticeText').textContent=message;
  $('#openNew').hidden=!link;
  if(link)$('#openNew').href=link;
  $('#notice').hidden=false;
}
$('.dismiss').onclick=()=>$('#notice').hidden=true;
function filter(){
  const q=$('#find').value.trim().toLocaleLowerCase('ru');
  const rows=[...document.querySelectorAll('#rows a')];
  for(const a of rows)a.hidden=!!((state && a.dataset.state!==state) || !((a.textContent+' '+a.dataset.key).toLocaleLowerCase('ru').includes(q)));
  $('#fresh').textContent=rows.filter(a=>a.dataset.state==='new').length;
  $('#total').textContent=rows.length;
  $('#empty').hidden=rows.some(a=>!a.hidden);
  for(const btn of document.querySelectorAll('nav button')){
    btn.classList.toggle('chosen',btn.dataset.state===state);
    btn.setAttribute('aria-pressed',String(btn.dataset.state===state));
  }
}
$('#find').oninput=filter;
$('#filters').onclick=e=>{const b=e.target.closest('button');if(b){state=b.dataset.state;filter();}};
filter();
if(location.hash==='#card' && innerWidth<851)$('#card')?.scrollIntoView();
$('#rows').addEventListener('click',e=>{
 const a=e.target.closest('a');
 if(a && innerWidth<851)a.hash='card';
});
function openDialog(selector){$(selector).showModal();$(selector+' .error').textContent='';}
$('#simulate').onclick=()=>openDialog('#signalDialog');
document.querySelectorAll('[data-close]').forEach(x=>x.onclick=()=>x.closest('dialog').close());
const samples={
 accident:['accelerometer','Датчик зарегистрировал удар и остановку автобуса.'],
 hard_braking:['accelerometer','Датчик зафиксировал резкое снижение скорости.'],
 passenger_fall:['camera','Камера зафиксировала падение пассажира в салоне.'],
 button:['button','В салоне нажата кнопка экстренного вызова.']
};
$('#kind').onchange=e=>{
  const [sensor,description]=samples[e.target.value];$('#source').value=sensor;
  if(!$('#description').value.trim()||Object.values(samples).some(x=>x[1]===$('#description').value))$('#description').value=description;
};
async function send(path,method,payload){
 if(busy)return;
 busy=true;
 try{
  const response=await fetch(path,{method,headers:{'Content-Type':'application/json'},body:JSON.stringify(payload)});
  const data=await response.json();
  if(!response.ok)throw Error(data.error||'Проверьте данные.');
  const next='/?id='+data.id+(innerWidth<851?'#card':'');
  if(id===data.id){history.replaceState(null,'',next);location.reload();}
  else location.assign(next);
 }catch(e){
  busy=false;
  const target=$('dialog[open] .error');
  if(target)target.textContent=e.message;else notice(e.message);
 }
}
$('#signal').onsubmit=e=>{
 e.preventDefault();const body=Object.fromEntries(new FormData(e.target));body.busId=Number(body.busId);
 send('/api/incidents','POST',body);
};
if($('#assign'))$('#assign').onsubmit=e=>{e.preventDefault();send(url+'/assign','PUT',{userId:Number(e.target.userId.value)});};
if($('#take'))$('#take').onclick=()=>send(url+'/status_change','PUT',{status:'in_progress'});
if($('#finish'))$('#finish').onclick=()=>openDialog('#closeDialog');
$('#resolve').onsubmit=e=>{
 e.preventDefault();const result=e.target.resolution.value.trim();
 if(!result){$('#resolve .error').textContent='Укажите, чем завершилась проверка.';return;}
 send(url+'/status_change','PUT',{status:'resolved',resolution:result});
};
if($('#files')){
 const files=$('#files'),button=$('#uploadButton');
 button.hidden=true;
 files.onchange=()=>{
   const all=[...files.files];
   let err='';
   if(all.some(f=>f.size>20*1024*1024))err='Слишком большой файл. Лимит — 20 МБ.';
   if(all.reduce((s,f)=>s+f.size,0)>44*1024*1024)err='Загрузите файлы несколькими порциями до 44 МБ.';
   $('#fileStatus').textContent=err||all.map(f=>f.name).join(' · ')||'Выберите фото или видео.';
   button.hidden=!all.length||!!err;
 };
}
// Изменяем только очередь. Открытая карточка и несохранённый текст остаются на месте.
let checking=false;
async function sync(){
 if(checking||busy)return;
 checking=true;
 try{
  const response=await fetch('/api/changes',{cache:'no-store'});
  if(!response.ok)throw Error();
  const next=await response.json();
  if(next.changeId!==revision){
   const data=await fetch('/'+(id?'?id='+id:''),{cache:'no-store'});
   if(!data.ok)throw Error();
   const fresh=new DOMParser().parseFromString(await data.text(),'text/html');
   $('#rows').replaceChildren(...fresh.querySelectorAll('#rows a'));
   filter();
   if(next.lastId>last){
    const row=$('#rows [data-key="'+next.lastId+'"]');
    const text=row?row.querySelector('strong').textContent+' · '+row.querySelector('.rowbase span').textContent:'Получен сигнал';
    notice('Новый инцидент № '+next.lastId+' · '+text,'/?id='+next.lastId);
    document.title='Новый инцидент № '+next.lastId+' · Автопост';
   }else if(id)notice('Журнал обновился. Откройте свежие данные карточки.','/?id='+id);
   revision=next.changeId;last=next.lastId;
  }
  $('#live').textContent='На связи';$('#live').classList.remove('offline');
 }catch(e){$('#live').textContent='Нет связи';$('#live').classList.add('offline');}
 finally{checking=false;}
}
setInterval(sync,2000);
document.addEventListener('visibilitychange',()=>{if(!document.hidden)sync()});
