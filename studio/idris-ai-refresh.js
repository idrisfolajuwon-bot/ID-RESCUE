/* Idris AI Studio — interface wiring (keeps the existing app logic intact) */
(()=>{
  'use strict';
  const $=(selector,root=document)=>root.querySelector(selector);
  const all=(selector,root=document)=>Array.from(root.querySelectorAll(selector));
  const put=(selector,value,root=document)=>{const node=$(selector,root);if(node)node.textContent=value;return node;};

  document.title='Idris AI Studio · by ID Labs';
  const themeMeta=$('meta[name="theme-color"]');
  const darkQuery=window.matchMedia&&window.matchMedia('(prefers-color-scheme: dark)');
  const syncThemeColor=()=>{if(themeMeta)themeMeta.setAttribute('content',darkQuery&&darkQuery.matches?'#14121C':'#FBFAF7');};
  syncThemeColor();
  if(darkQuery){if(darkQuery.addEventListener)darkQuery.addEventListener('change',syncThemeColor);else if(darkQuery.addListener)darkQuery.addListener(syncThemeColor);}

  if(!$('link[data-idris-inter]')){
    const font=document.createElement('link');
    font.rel='stylesheet';font.href='https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700;800&display=swap';
    font.dataset.idrisInter='true';document.head.appendChild(font);
  }

  const authBrand=$('.auth-brand');
  if(authBrand){
    authBrand.replaceChildren();
    const name=document.createElement('strong');name.textContent='Idris AI Studio';
    const by=document.createElement('span');by.textContent='by ID Labs';
    authBrand.append(name,by);
  }
  put('.brand-name','Idris AI');
  put('.brand-sub','Idris AI Studio · by ID Labs');
  put('.topbar-overline','Idris AI Studio · by ID Labs');
  put('.crumb','Idris AI');
  put('.welcome-kicker','Idris AI Studio');
  put('#chatFirstGreeting h1','Where should we begin?');
  put('.welcome-subtitle','Ask Idris AI to shape an idea, make a plan, or bring clarity to your notes.');
  put('#vault .hero h1','Library');
  put('#vault .hero p','Your ideas, prompts, drafts and app concepts in one calm place.');
  put('#abGenerate','Build app');
  put('#abDownload','Download');
  put('#abSaveVault','Save to Library');
  put('.ab-notice b','Idris AI Studio Builder · Build, edit, repair and upgrade');
  const builderHeading=$('.ab-heading h1');
  if(builderHeading)builderHeading.textContent='What should we build?';
  const builderIntro=$('.ab-heading p');
  if(builderIntro)builderIntro.textContent='Describe your idea. Idris AI will build it, then you can preview, save and download your app.';
  const titleField=$('#abTitle');if(titleField)titleField.placeholder='e.g. Budget tracker';
  const promptField=$('#abPrompt');if(promptField)promptField.placeholder='Describe what the app should do. Include the features and screens you need.';
  const chatDraft=$('#chatDraft');if(chatDraft){chatDraft.placeholder='Message Idris AI';chatDraft.setAttribute('aria-label','Message Idris AI');}
  const chatNote=$('.chat-compose-note');if(chatNote)chatNote.textContent='Idris AI can make mistakes. Check important information.';
  const accountName=$('.side-bottom .profile b');if(accountName)accountName.textContent='ID Labs';
  const accountCaption=$('.side-bottom .profile small');if(accountCaption)accountCaption.textContent='Idris AI Studio';

  /* Keep every existing tool available, but make the three requested destinations primary. */
  const nav=$('#sideNav');
  if(nav&&!nav.dataset.idrisReordered){
    const primaryPages=['chat','appbuilder','vault'];
    const primary=primaryPages.map(page=>nav.querySelector('[data-page="'+page+'"]'));
    const sections=all(':scope > .sidebar-nav-section',nav);
    if(primary.every(Boolean)){
      const core=document.createElement('div');core.className='idris-workspace-nav';
      const heading=document.createElement('div');heading.className='idris-workspace-label';heading.textContent='Workspace';
      core.appendChild(heading);
      primary.forEach(button=>core.appendChild(button));
      const more=document.createElement('details');more.className='sidebar-more-tools';
      const summary=document.createElement('summary');summary.textContent='More tools';
      const moreBody=document.createElement('div');moreBody.className='sidebar-more-tools-body';
      sections.forEach(section=>{
        all('.nav-group-label',section).forEach(label=>{
          if(label.textContent.trim().toLowerCase()==='workspace')label.remove();
        });
        if(section.querySelector('button[data-page]'))moreBody.appendChild(section);
      });
      more.append(summary,moreBody);
      const photoLab=document.createElement('a');
      photoLab.href='./photo-lab.html';
      photoLab.className='idris-photo-lab-link';
      photoLab.textContent='▧  Photo Lab';
      photoLab.setAttribute('aria-label','Open Photo Lab image editor');
      photoLab.style.cssText='display:flex;align-items:center;min-height:42px;margin:6px 4px 2px;padding:10px 12px;border:1px solid #e5e1f5;border-radius:11px;background:#f2f0ff;color:#5144c7;text-decoration:none;font-size:13px;font-weight:650';
      moreBody.appendChild(photoLab);
      nav.replaceChildren(core,more);
      nav.dataset.idrisReordered='true';
    }
  }

  /* The original go(page) routine keeps the same buttons and click handlers. */
  const chatPage=$('#chat');
  const crumb=$('#crumb');
  const keepChatTitle=()=>{
    if(chatPage&&chatPage.classList.contains('active')&&crumb&&crumb.textContent!=='Idris AI')crumb.textContent='Idris AI';
  };
  keepChatTitle();
  if(crumb&&window.MutationObserver){
    const observer=new MutationObserver(keepChatTitle);
    observer.observe(crumb,{childList:true,characterData:true,subtree:true});
  }
  if(chatPage&&window.MutationObserver){
    const observer=new MutationObserver(keepChatTitle);
    observer.observe(chatPage,{attributes:true,attributeFilter:['class']});
  }

  /* Lightweight, delegated response actions: one listener for the whole chat. */
  const responseLog=$('#chatLog');
  if(responseLog&&!responseLog.dataset.idrisActionsBound){
    responseLog.dataset.idrisActionsBound='true';
    responseLog.addEventListener('click',async event=>{
      const button=event.target.closest('[data-idris-action]');
      if(!button||!responseLog.contains(button))return;
      const bubble=button.closest('.bubble.assistant');
      if(!bubble)return;
      const action=button.dataset.idrisAction;
      const answer=bubble.dataset.idrisResponse||(()=>{const copy=bubble.cloneNode(true);copy.querySelectorAll('.idris-response-actions,.idris-response-more').forEach(node=>node.remove());return copy.innerText||''})();
      const announce=message=>{button.title=message;button.setAttribute('aria-label',message);};
      if(action==='copy'){
        try{await navigator.clipboard.writeText(answer);announce('Copied');}
        catch{announce('Copy unavailable');}
      }else if(action==='good'||action==='bad'){
        const selected=action==='good'?'good':'bad';
        bubble.querySelectorAll('[data-idris-action="good"],[data-idris-action="bad"]').forEach(item=>{item.classList.toggle('is-selected',item===button);item.setAttribute('aria-pressed',String(item===button))});
        try{localStorage.setItem('idris-response-feedback-v1',JSON.stringify({choice:selected,at:Date.now(),sample:answer.slice(0,120)}));}catch{}
        announce(selected==='good'?'Feedback saved':'Feedback saved');
      }else if(action==='share'){
        try{if(navigator.share)await navigator.share({title:'IDRIS AI response',text:answer});else if(navigator.clipboard?.writeText){await navigator.clipboard.writeText(answer);announce('Copied to share');}else announce('Sharing unavailable');}
        catch(error){if(error?.name!=='AbortError')announce('Share unavailable');}
      }else if(action==='regenerate'){
        if(typeof window.idrisRegenerateLastReply==='function')window.idrisRegenerateLastReply(bubble);
        else announce('Regenerate unavailable');
      }else if(action==='read'){
        if(!('speechSynthesis' in window)||typeof SpeechSynthesisUtterance==='undefined'){announce('Read aloud unavailable');return;}
        window.speechSynthesis.cancel();const utterance=new SpeechSynthesisUtterance(answer);window.speechSynthesis.speak(utterance);announce('Reading aloud');
      }else if(action==='more'){
        const existing=bubble.querySelector('.idris-response-more');
        if(existing){existing.remove();button.setAttribute('aria-expanded','false');return;}
        responseLog.querySelectorAll('.idris-response-more').forEach(menu=>menu.remove());
        const menu=document.createElement('div');menu.className='idris-response-more';menu.setAttribute('role','group');menu.setAttribute('aria-label','More response actions');
        [['read','Read aloud'],['save','Save to Library'],['send-chatdun','Send to CHATDUN']].forEach(([name,label])=>{const item=document.createElement('button');item.type='button';item.dataset.idrisAction=name;item.textContent=label;menu.appendChild(item)});
        bubble.appendChild(menu);button.setAttribute('aria-expanded','true');
      }else if(action==='send-chatdun'){
        const text=String(answer||'').trim();
        if(!text){announce('Nothing to send');return;}
        const payload={source:'idris-ai-studio',text:text.slice(0,30000),createdAt:Date.now()};
        try{localStorage.setItem('idris-ai-studio-to-chatdun-v1',JSON.stringify(payload));}
        catch(error){announce('Could not prepare the CHATDUN draft');return;}
        if(text.length>30000)announce('Long reply shortened for CHATDUN');
        window.location.assign('https://idrisfolajuwon-bot.github.io/chatdun/app/?from=idris-ai-studio');
      }else if(action==='save'){
        if(typeof window.idrisSaveToVault==='function'){window.idrisSaveToVault('AI Response','Saved IDRIS response',answer);announce('Saved to Library');}
        else announce('Library unavailable');
        bubble.querySelector('.idris-response-more')?.remove();
      }
    });
  }

  /* Lovable-approved welcome prompts, adapted to the existing chat composer. */
  const greeting = $('#chatFirstGreeting');
  const promptItems = [
    ['✦','Shape an idea','Turn a rough thought into a clear concept','Help me turn a rough idea into a clear, practical product concept.'],
    ['☷','Make a plan','Break a goal into focused steps','Create a simple three-step plan for a project I want to complete.'],
    ['✎','Improve my writing','Make a draft clearer and more natural','Give me a checklist for making my writing clearer and more natural.'],
    ['◎','Understand people','Find patterns in feedback','How should I organize customer feedback to find the most useful patterns?']
  ];
  if(greeting&&!$('.idris-prompt-grid',greeting)){
    const grid=document.createElement('div');
    grid.className='idris-prompt-grid';
    promptItems.forEach(([icon,title,description,prompt])=>{
      const button=document.createElement('button');
      button.type='button';
      button.className='idris-prompt-card';
      button.setAttribute('aria-label',title+': '+description);
      const mark=document.createElement('span');mark.className='idris-prompt-icon';mark.setAttribute('aria-hidden','true');mark.textContent=icon;
      const copy=document.createElement('span');copy.className='idris-prompt-copy';
      const heading=document.createElement('strong');heading.textContent=title;
      const detail=document.createElement('small');detail.textContent=description;
      copy.append(heading,detail);button.append(mark,copy);
      button.addEventListener('click',()=>{
        const field=$('#chatDraft');
        if(!field)return;
        field.value=prompt;
        field.dispatchEvent(new Event('input',{bubbles:true}));
        field.focus();
      });
      grid.appendChild(button);
    });
    greeting.appendChild(grid);
  }

  /* Keep the chat workspace sized to the actually visible phone viewport.
     Android keyboards shrink visualViewport; this avoids pushing the composer off-screen. */
  const visualViewport=window.visualViewport;
  const syncVisibleHeight=()=>{
    const height=visualViewport&&visualViewport.height>0?visualViewport.height:window.innerHeight;
    if(Number.isFinite(height)&&height>0)document.documentElement.style.setProperty('--idris-app-height',Math.round(height)+'px');
  };
  syncVisibleHeight();
  window.addEventListener('resize',syncVisibleHeight,{passive:true});
  window.addEventListener('orientationchange',syncVisibleHeight,{passive:true});
  if(visualViewport){
    visualViewport.addEventListener('resize',syncVisibleHeight,{passive:true});
    visualViewport.addEventListener('scroll',syncVisibleHeight,{passive:true});
  }

})();