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
        const payload={source:'idris-ai-studio',text:text.slice(0,60000),createdAt:Date.now()};
        try{localStorage.setItem('idris-ai-studio-to-chatdun-v1',JSON.stringify(payload));}
        catch(error){announce('Could not prepare the CHATDUN draft');return;}
        if(text.length>60000)announce('Long reply shortened for CHATDUN');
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


  /* IDRIS STUDIO UPGRADES — guided onboarding, prompt library, accessibility and shortcuts */
  const highContrastKey='idris-ai-high-contrast-v1';
  const setHighContrast=enabled=>{
    document.body.classList.toggle('idris-high-contrast',!!enabled);
    try{localStorage.setItem(highContrastKey,enabled?'on':'off')}catch{}
  };
  try{setHighContrast(localStorage.getItem(highContrastKey)==='on')}catch{}

  const addHighContrastPreference=()=>{
    const title=$('#studioDialogTitle'),body=$('#studioDialogBody');
    if(!title||!body||title.textContent.trim()!=='Appearance'||$('#idrisHighContrastToggle',body))return;
    const block=document.createElement('div');block.className='idris-contrast-setting';
    const copy=document.createElement('p');copy.textContent='High contrast makes text, borders and focus indicators easier to distinguish.';
    const button=document.createElement('button');button.type='button';button.className='studio-choice-btn';button.id='idrisHighContrastToggle';
    const refresh=()=>{const enabled=document.body.classList.contains('idris-high-contrast');button.textContent='High contrast: '+(enabled?'On':'Off');button.setAttribute('aria-pressed',String(enabled));};
    button.addEventListener('click',()=>{setHighContrast(!document.body.classList.contains('idris-high-contrast'));refresh();});
    block.append(copy,button);body.appendChild(block);refresh();
  };
  if(window.MutationObserver){
    const appearanceObserver=new MutationObserver(addHighContrastPreference);
    appearanceObserver.observe(document.body,{childList:true,subtree:true,characterData:true});
  }

  /* A small first-run tour. It never changes account data and can be skipped. */
  const onboardingKey='idris-studio-onboarding-v1';
  const tourSteps=[
    {title:'Welcome to IDRIS AI STUDIO',body:'This is your workspace for asking questions, creating images, researching ideas and building projects. Let’s take a quick look around.',page:'chat',target:'#chatDraft',label:'Your chat composer'},
    {title:'Your workspace tools',body:'Open the navigation to reach App Builder, Image Studio, AI Eyes, Research and your other tools. On a phone, use the menu button if the sidebar is closed.',page:'chat',target:'#sideNav',label:'Studio navigation'},
    {title:'Your Library',body:'Save useful prompts, AI responses and project notes here. You can also export a backup before changing devices.',page:'vault',target:'#vault',label:'Your saved work'},
    {title:'Prompt Studio',body:'Use ready-made templates or write your own prompt. Templates are starting points — edit them before sending anything to an AI.',page:'prompts',target:'#prompts',label:'Prompt templates'}
  ];
  let tourOverlay=null,tourIndex=0,tourStarted=false;
  const closeTour=completed=>{
    if(completed){try{localStorage.setItem(onboardingKey,'done')}catch{}}
    tourOverlay?.remove();tourOverlay=null;
  };
  const renderTourStep=()=>{
    if(!tourOverlay)return;
    const step=tourSteps[tourIndex];
    if(step.page){const navButton=$('#sideNav [data-page="'+step.page+'"]');if(navButton&&!navButton.classList.contains('active'))navButton.click();}
    const title=$('.idris-tour-title',tourOverlay),body=$('.idris-tour-copy',tourOverlay),count=$('.idris-tour-count',tourOverlay),back=$('.idris-tour-back',tourOverlay),next=$('.idris-tour-next',tourOverlay);
    title.textContent=step.title;body.textContent=step.body;count.textContent=(tourIndex+1)+' of '+tourSteps.length+' · '+step.label;
    back.disabled=tourIndex===0;next.textContent=tourIndex===tourSteps.length-1?'Finish':'Next';
  };
  const startTour=()=>{
    if(tourOverlay)return;
    tourIndex=0;tourOverlay=document.createElement('div');tourOverlay.className='idris-tour-backdrop';tourOverlay.setAttribute('role','presentation');
    const card=document.createElement('section');card.className='idris-tour-card';card.setAttribute('role','dialog');card.setAttribute('aria-modal','true');card.setAttribute('aria-labelledby','idrisTourTitle');
    const kicker=document.createElement('span');kicker.className='idris-tour-kicker';kicker.textContent='YOUR QUICK STUDIO TOUR';
    const title=document.createElement('h2');title.className='idris-tour-title';title.id='idrisTourTitle';
    const copy=document.createElement('p');copy.className='idris-tour-copy';
    const count=document.createElement('p');count.className='idris-tour-count';
    const actions=document.createElement('div');actions.className='idris-tour-actions';
    const skip=document.createElement('button');skip.type='button';skip.className='idris-tour-skip';skip.textContent='Skip tour';
    const back=document.createElement('button');back.type='button';back.className='idris-tour-back';back.textContent='Back';
    const next=document.createElement('button');next.type='button';next.className='idris-tour-next';next.textContent='Next';
    skip.addEventListener('click',()=>closeTour(true));
    back.addEventListener('click',()=>{if(tourIndex>0){tourIndex--;renderTourStep()}});
    next.addEventListener('click',()=>{if(tourIndex<tourSteps.length-1){tourIndex++;renderTourStep()}else closeTour(true)});
    actions.append(skip,back,next);card.append(kicker,title,copy,count,actions);tourOverlay.appendChild(card);document.body.appendChild(tourOverlay);
    renderTourStep();next.focus();
    tourOverlay.addEventListener('click',event=>{if(event.target===tourOverlay)closeTour(true)});
  };
  const appIsReady=()=>{const gate=$('#authGate'),shell=$('.shell');return !!(gate&&shell&&gate.hidden&&shell.style.visibility!=='hidden')};
  const maybeStartTour=()=>{
    if(tourStarted||!appIsReady())return;
    let done=false;try{done=localStorage.getItem(onboardingKey)==='done'}catch{done=true}
    if(done)return;tourStarted=true;
    window.setTimeout(()=>{if(appIsReady())startTour();else tourStarted=false},700);
  };
  if(window.MutationObserver){
    const readyObserver=new MutationObserver(maybeStartTour);
    readyObserver.observe(document.body,{attributes:true,subtree:true,attributeFilter:['hidden','style']});
  }
  window.addEventListener('load',maybeStartTour,{once:true});window.setTimeout(maybeStartTour,900);

  /* Prompt library: locally stored examples; selecting one only fills the editor. */
  const promptTemplates=[
    {category:'Study',title:'JAMB study plan',description:'Build a realistic revision timetable.',type:'learning',idea:'Create a realistic JAMB study plan for the subjects I am preparing. Ask me for my available study hours if needed. Break topics into manageable sessions, include practice questions, revision and rest, and show how I can track progress without promising a particular score.'},
    {category:'Study',title:'Explain a difficult topic',description:'Learn a topic from the basics.',type:'learning',idea:'Teach me this topic from the very beginning using simple language. Explain each important term, give a practical example, show the steps clearly, then give me a few practice questions with answers at the end: [TOPIC].'},
    {category:'Business',title:'₦0-start business test',description:'Check a small idea before spending.',type:'business',idea:'Evaluate this small business idea for a beginner in Nigeria who wants to start with ₦0. Identify the likely customers, how to test demand without spending money, realistic risks, free ways to reach customers, and what evidence would show that the idea is worth continuing. Do not promise income.'},
    {category:'Business',title:'Customer WhatsApp reply',description:'Write a clear, polite customer response.',type:'writing',idea:'Write a polite, natural WhatsApp reply to this customer. Be helpful and professional, keep it concise, do not invent prices, stock availability or delivery promises, and ask one useful question if information is missing: [CUSTOMER MESSAGE].'},
    {category:'Technology',title:'Plan a phone-first app',description:'Turn an idea into buildable screens.',type:'business',idea:'Turn this app idea into a beginner-friendly product specification for a phone-first web app. List the main users, core problem, essential screens, user journey, free or low-cost technology choices, privacy risks and a small first version. Separate essential features from future ideas: [APP IDEA].'},
    {category:'Technology',title:'Safe Android troubleshooting',description:'Diagnose a phone issue carefully.',type:'learning',idea:'Help me troubleshoot this Android problem safely. Start with simple checks that do not erase data or change important security settings. Explain what each check tells me, identify when to stop, and do not assume a cause without evidence: [PHONE PROBLEM].'},
    {category:'Everyday',title:'Fact-check a claim',description:'Separate evidence from assumptions.',type:'learning',idea:'Fact-check this claim. Break it into separate testable statements, identify what evidence would support or weaken each one, distinguish verified facts from assumptions, and say clearly when a claim cannot be confirmed from the information available: [CLAIM].'},
    {category:'Everyday',title:'Yoruba and English translation',description:'Preserve meaning and natural tone.',type:'writing',idea:'Translate this text between English and natural Yoruba. Preserve the original meaning and tone, explain any phrase that has no exact equivalent, and do not add new information: [TEXT].'}
  ];
  const promptPage=$('#prompts'),promptBuilder=$('#prompts .grid');
  if(promptPage&&promptBuilder&&!$('#idrisPromptLibrary')){
    const panel=document.createElement('section');panel.className='panel idris-prompt-library';panel.id='idrisPromptLibrary';
    const heading=document.createElement('div');heading.className='idris-prompt-library-head';
    const headingCopy=document.createElement('div');const title=document.createElement('h2');title.textContent='PROMPT LIBRARY';const note=document.createElement('p');note.textContent='Choose a starting point. It fills the prompt editor — nothing is sent automatically.';headingCopy.append(title,note);
    const search=document.createElement('input');search.type='search';search.placeholder='Search templates…';search.setAttribute('aria-label','Search prompt templates');search.className='idris-prompt-search';
    const filter=document.createElement('select');filter.setAttribute('aria-label','Filter prompt templates');filter.className='idris-prompt-filter';
    ['All','Study','Business','Technology','Everyday'].forEach(name=>{const option=document.createElement('option');option.value=name;option.textContent=name;filter.appendChild(option)});
    heading.append(headingCopy);const tools=document.createElement('div');tools.className='idris-prompt-library-tools';tools.append(search,filter);
    const grid=document.createElement('div');grid.className='idris-template-grid';grid.setAttribute('aria-live','polite');
    const renderTemplates=()=>{
      const q=search.value.trim().toLowerCase(),category=filter.value;
      const matches=promptTemplates.filter(item=>(category==='All'||item.category===category)&&(!q||(item.title+' '+item.description+' '+item.idea).toLowerCase().includes(q)));
      grid.replaceChildren();
      if(!matches.length){const empty=document.createElement('p');empty.className='idris-template-empty';empty.textContent='No templates match that search.';grid.appendChild(empty);return;}
      matches.forEach(item=>{
        const button=document.createElement('button');button.type='button';button.className='idris-template-card';
        const tag=document.createElement('small');tag.textContent=item.category;
        const name=document.createElement('strong');name.textContent=item.title;
        const desc=document.createElement('span');desc.textContent=item.description;
        const action=document.createElement('em');action.textContent='Use template ↗';
        button.append(tag,name,desc,action);
        button.addEventListener('click',()=>{
          const type=$('#promptType'),idea=$('#promptIdea');
          if(type)type.value=item.type;if(idea){idea.value=item.idea;idea.dispatchEvent(new Event('input',{bubbles:true}));idea.focus();idea.scrollIntoView({behavior:'smooth',block:'center'});}
        });
        grid.appendChild(button);
      });
    };
    search.addEventListener('input',renderTemplates);filter.addEventListener('change',renderTemplates);
    panel.append(heading,tools,grid);promptPage.insertBefore(panel,promptBuilder);renderTemplates();
  }

  /* Keyboard shortcuts are optional and do nothing while typing in another field. */
  let shortcutDialog=null;
  const showShortcutHelp=()=>{
    if(shortcutDialog){shortcutDialog.remove();shortcutDialog=null;}
    const overlay=document.createElement('div');overlay.className='idris-tour-backdrop idris-shortcut-backdrop';
    const card=document.createElement('section');card.className='idris-tour-card idris-shortcut-card';card.setAttribute('role','dialog');card.setAttribute('aria-modal','true');card.setAttribute('aria-labelledby','idrisShortcutTitle');
    const kicker=document.createElement('span');kicker.className='idris-tour-kicker';kicker.textContent='QUICK CONTROLS';
    const title=document.createElement('h2');title.id='idrisShortcutTitle';title.textContent='Keyboard shortcuts';
    const list=document.createElement('div');list.className='idris-shortcut-list';
    [['Ctrl / ⌘ + Alt + J','New chat'],['Ctrl / ⌘ + Alt + F','Search chat history'],['Ctrl / ⌘ + Alt + /','Show shortcuts'],['/','Focus the chat composer (when not typing)'],['Esc','Close this guide or menu']].forEach(([key,label])=>{const row=document.createElement('div');row.className='idris-shortcut-row';const k=document.createElement('kbd');k.textContent=key;const v=document.createElement('span');v.textContent=label;row.append(k,v);list.appendChild(row)});
    const close=document.createElement('button');close.type='button';close.className='idris-tour-next';close.textContent='Close';close.addEventListener('click',()=>{overlay.remove();shortcutDialog=null});
    card.append(kicker,title,list,close);overlay.appendChild(card);document.body.appendChild(overlay);shortcutDialog=overlay;close.focus();
    overlay.addEventListener('click',event=>{if(event.target===overlay){overlay.remove();shortcutDialog=null}});
  };
  const shortcutMenu=$('#chatMoreMenu');
  if(shortcutMenu&&!shortcutMenu.querySelector('[data-idris-shortcut-help]')){
    const helpButton=document.createElement('button');helpButton.type='button';helpButton.className='chat-menu-item';helpButton.dataset.idrisShortcutHelp='true';helpButton.textContent='Keyboard shortcuts';
    helpButton.addEventListener('click',()=>{shortcutMenu.hidden=true;$('#chatMoreBtn')?.setAttribute('aria-expanded','false');showShortcutHelp()});
    shortcutMenu.appendChild(helpButton);
  }
  document.addEventListener('keydown',event=>{
    if(event.key==='Escape'){if(tourOverlay)closeTour(true);if(shortcutDialog){shortcutDialog.remove();shortcutDialog=null;}return;}
    const target=event.target,typing=target instanceof Element&&!!target.closest('input,textarea,select,[contenteditable="true"]');
    if((event.ctrlKey||event.metaKey)&&event.altKey&&!typing){
      const key=event.key.toLowerCase();
      if(key==='j'){event.preventDefault();($('#newConversation')||$('[data-new-chat]'))?.click();}
      else if(key==='f'){event.preventDefault();const field=$('#sidebarHistorySearch')||$('#historySearch');field?.focus();field?.scrollIntoView({behavior:'smooth',block:'nearest'});}
      else if(key==='/'){event.preventDefault();showShortcutHelp();}
    }else if(event.key==='/'&&!typing&&!event.ctrlKey&&!event.metaKey&&!event.altKey){
      const chat=$('#chat');if(chat?.classList.contains('active')){event.preventDefault();$('#chatDraft')?.focus();}
    }
  });

})();