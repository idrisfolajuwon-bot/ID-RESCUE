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
  put('#chatFirstGreeting h1','Idris AI');
  put('.welcome-subtitle','Ask a question, explore an idea or build something useful.');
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
      nav.replaceChildren(core,more);
      nav.dataset.idrisReordered='true';
    }
  }

  /* The original go(page) routine keeps the same buttons and click handlers. */
  const chatPage=$('#chat');
  const crumb=$('#crumb');
  const keepChatTitle=()=>{
    if(chatPage&&chatPage.classList.contains('active')&&crumb)crumb.textContent='Idris AI';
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
})();