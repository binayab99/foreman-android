import json,re
cat=json.load(open('cat.json',encoding='utf8')); arb=json.load(open('st/catalog/en.arb',encoding='utf8'))
eff=set(open('keys_effective.txt',encoding='utf8').read().split())
A=lambda k:arb.get('web.admin.settings.'+k)
ex=lambda first,firstLabel:[[first,firstLabel],['prefer_transcode_nodes',A('playback.execution.preferNodes')],['transcode_nodes_only',A('playback.execution.nodesOnly')]]
langs=[l.split(':') for l in 'en:English|es:Spanish|fr:French|de:German|it:Italian|pt:Portuguese|nl:Dutch|sv:Swedish|no:Norwegian|da:Danish|fi:Finnish|pl:Polish|cs:Czech|hu:Hungarian|ro:Romanian|tr:Turkish|el:Greek|ru:Russian|uk:Ukrainian|ar:Arabic|he:Hebrew|hi:Hindi|ne:Nepali|th:Thai|vi:Vietnamese|id:Indonesian|ja:Japanese|ko:Korean|zh:Chinese'.split('|')]
OPT={'subtitle_ai.transcribe_quota_period':[['day','24 hours'],['week','7 days'],['month','30 days']],
'metadata.fallback_language':langs+[['original',A('libraryMetadata.general.fallbackLanguage.original')]],
'subtitles.sync_execution':ex('local',A('playback.execution.localServer')),
'playback.chapter_thumbnail_execution':ex('local',A('playback.execution.thisServer')),'playback.trickplay_execution':ex('local',A('playback.execution.thisServer')),
'playback.hw_accel':[['auto',A('playback.hwAccel.auto')],['qsv','Intel Quick Sync (QSV)'],['vaapi','VA-API'],['nvenc','NVIDIA NVENC'],['videotoolbox','VideoToolbox (macOS)'],['none','None (software)']],
'playback.transcode_preset':[['speed',A('playback.transcoding.presetSpeed')],['balanced',A('playback.transcoding.presetBalanced')],['quality',A('playback.transcoding.presetQuality')]],
'catalog.search.provider':[['postgres','Built-in (Postgres)'],['meilisearch','Meilisearch']],
'email.smtp_security':[['starttls','STARTTLS'],['tls','TLS (implicit)'],['none','None (insecure)']]}
PAGES=[('general','General','Name, addresses, database','settings','blue',['GeneralSettings','DirectConnections','RedisGroup']),
('signin','Sign-in','Passwords, sign-ups, tokens','lock','rose',['SignInSettings']),
('security','Security and limits','Rate limits and private addresses','shield','rose',['SecurityAccessSettings']),
('metadata','Libraries and metadata','Languages, scanning, matching, subtitles sync','library','mint',['LibraryMetadataSettings','ProvidersSettings']),
('playback','Playback','Transcoding, previews, resume, markers','play','violet',['PlaybackSettings','MarkerSettingsGroup']),
('downloads','Downloads','Prepared files, budgets, limits','download','mint',['DownloadsSettings']),
('search','Search','Search engine and indexing','search','blue',['SearchSettings']),
('ai','AI features','Subtitles, descriptions, recommendations','ai','violet',['AISettings']),
('appearance','Appearance','Badges and branding','palette','amber',['AppearanceSettings']),
('notifications','Notifications','Push, email, Discord and webhooks','bell','amber',['NotificationsAdminSettings']),
('email','Email','Mail server','mail','amber',['EmailSettings']),
('compat','Jellyfin and Audiobookshelf apps','Let other apps connect','devices','violet',['CompatibilityProxiesSettings']),
('storage','Storage','Artwork and S3','storage','mint',['StorageSettings']),
('backup','Backups','Schedule and destination','backup','blue',[]),
('logging','Logging','Log level and retention','log','blue',['LoggingSettings'])]
f=lambda key,label,type='text',**k:dict(key=key,label=label,type=type,**k)
eg=[['prefer_proxy','Prefer proxy'],['proxy_only','Proxy only'],['prefer_api','Prefer API server'],['api_only','API server only']]
exo=[['prefer_transcode','Prefer transcode node'],['prefer_worker','Prefer any worker'],['worker_only','Worker nodes only'],['prefer_api','Prefer API server'],['api_only','API server only']]
s3=lambda p,sec:[f(p+'endpoint','Endpoint'),f(p+'bucket','Bucket'),f(p+'key_prefix','Folder inside the bucket'),f(p+'region','Region'),f(p+'access_key','Access key','secret'),f(p+'secret_key','Secret key','secret'),f(p+'path_style','Put the bucket name in the URL path','toggle')]
X={'playback':[('Resume and pausing',[f('playback.min_resume_unit','Measure resume point in','select',options=[['percent','Percent watched'],['minutes','Minutes watched']]),f('playback.min_resume_threshold','Continue Watching after','number',unit='%',desc='Used when measured in percent.'),f('playback.min_resume_minutes','Continue Watching after','number',unit='min',desc='Used when measured in minutes.'),f('playback.paused_session_timeout_minutes','End paused playback after','number',unit='min')]),
 ('Where playback work runs',[f('playback.routing.direct_play_egress','Direct play egress','select',options=eg,adv=True),f('playback.routing.remux_execution','Remux execution','select',options=exo,adv=True),f('playback.routing.remux_egress','Remux egress','select',options=eg,adv=True),f('playback.routing.video_transcode_execution','Video transcode execution','select',options=exo,adv=True),f('playback.routing.video_transcode_egress','Video transcode egress','select',options=eg,adv=True)])],
'metadata':[('Scan schedule',[f('scanner.schedule','Library scan schedule',desc='Cron format, for example */15 * * * *'),f('scanner.file_removal_grace','Keep missing files for',type='duration'),f('scanner.empty_trash_after_scan','Empty trash after scan','toggle',adv=True)]),('Languages and ratings',[f('metadata.saved_languages','Saved metadata languages',desc='Language codes separated by commas.'),f('catalog.extra_rating_sources','Extra rating sources',desc='Separated by commas.')])],
'ai':[('Providers and models',[f('ai.chat_model','Text model'),f('ai.reasoning_effort','Reasoning level',adv=True),f('ai.asr_model','Speech model')]),('Recommendations',[f('recommendations.enabled','Recommendations','toggle'),f('recommendations.embedding_model','Embedding model'),f('recommendations.diversity_lambda','Variety',type='decimal',desc='0 favours variety, 1 favours closest matches.',adv=True),f('recommendations.taste_decay_half_life_days','Taste fades after','number',unit='days',adv=True),f('recommendations.taste_profiles_cron','Taste profile schedule',adv=True),f('recommendations.embeddings_cron','Embedding schedule',adv=True),f('recommendations.cowatch_cron','Watched-together schedule',adv=True),f('recommendations.recommendations_cron','Recommendation schedule',adv=True)]),('Watch companion',[f('watch_companion.enabled','Watch companion','toggle'),f('watch_companion.chat_model','Model',adv=True)])],
'appearance':[('Branding',[f('branding.accent_color','Accent color',desc='Hex color, for example #3B82F6'),f('theme.catalog_url','Theme catalog address',adv=True)])],
'notifications':[('Channels',[f('notifications.ui_enabled','In-app notifications','toggle'),f('notifications.web_push_enabled','Browser push','toggle'),f('notifications.email_enabled','Email','toggle'),f('notifications.discord_enabled','Discord','toggle'),f('notifications.webhooks_enabled','Webhooks','toggle'),f('notifications.server_channels_enabled','Server channels','toggle')])],
'signin':[('Sessions',[f('auth.access_token_expiry','Access token lasts','duration',adv=True),f('auth.refresh_token_expiry','Stay signed in for','duration')])],
'backup':[('Backups',[f('backup.enabled','Nightly backups','toggle'),f('backup.time','Time of day',desc='24-hour time, for example 04:00'),f('backup.keep','Copies to keep','number'),f('backup.before_upgrade','Back up before upgrades','toggle'),f('backup.include_subtitles','Include subtitles','toggle'),f('backup.include_intro_fingerprints','Include intro fingerprints','toggle')]),('Destination',[f('backup.destination','Save backups to','select',options=[['default','Default location'],['s3','S3']])]+s3('backup.s3.',1))],
'storage':[('Image storage (S3)',s3('s3.public_',1)+[f('s3.public_read_endpoint','Address clients download from')]),('Private storage (S3)',s3('s3.private_',1))],
'logging':[('Activity and diagnostics',[f('activitylog.retention_days','Keep activity log for','number',unit='days'),f('diagnostics.uploads_enabled','Accept diagnostic reports from apps','toggle'),f('diagnostics.retention_days','Keep diagnostic reports for','number',unit='days'),f('taskmanager.history_retention_days','Keep task history for','number',unit='days'),f('autoscan.events_retention_days','Keep autoscan events for','number',unit='days'),f('opslog.capture_level','Lowest level saved','select',options=[['debug','Debug'],['info','Info'],['warn','Warn'],['error','Error']])])]}
KEEP={'email.smtp_host','understory.enabled','discord.client_id','mdblist.api_key','s3.public_token_secret','email.from_address','redis.url','discord.client_secret','email.smtp_username','discord.bot_token','email.smtp_password','download.artifact_dir','catalog.search.meilisearch.api_key'}
out=[];seen=set()
for pid,title,sub,icon,accent,srcs in PAGES:
    groups=[]
    def grp(t,foot=None):
        for g in groups:
            if g['title']==t: return g
        g=dict(title=t,fields=[]); 
        if foot: g['footer']=foot
        groups.append(g); return g
    for s in srcs:
        for r in cat:
            if not r['page'].startswith(s) or r['key'] in seen or ' ' in r['key']: continue
            if r['key']=='redis.url' and r['comp']!='SecretField': continue
            seen.add(r['key'])
            t={'LimitField':'limit','SecretField':'secret','PathSettingField':'text','AddressListField':'text'}.get(r['comp'],r['type'] or 'text')
            o=OPT.get(r['key']) or r.get('options')
            gt=r['group']
            if not gt: gt={'PlaybackSettings':'Preview images','NotificationsAdminSettings':'Discord application','ProvidersSettings':'MDBList','StorageSettings':'Download links'}.get(r['page'],title)
            e=dict(key=r['key'],label=r['label'],type=t)
            if r['comp']=='AddressListField': e['desc']='Separated by commas.'
            d=' '.join(x for x in (r['desc'],r['hint']) if x)
            if d: e['desc']=re.sub(r'\{[^}]*\}|<[^>]*>','',d)
            if r.get('unit'): e['unit']=r['unit']
            if r.get('scale'): e['scale']=r['scale']
            if isinstance(o,list): e['options']=o
            elif t=='select': e['type']='text'; print('no options',r['key'],o)
            if r['adv']: e['adv']=True
            if r.get('sub') and gt!=r['sub'] and pid=='playback' and 'tone' in r['key'] and 'chapter' in r['key']: e['label']+=' (chapter thumbnails)'
            grp(gt,r['gdesc'])['fields'].append(e)
    for gt,fs in X.get(pid,[]):
        for x in fs:
            if x['key'] not in eff and not x['type']=='secret' and not x['key'].startswith(('s3.','backup.s3.')): print('NOT EFFECTIVE',x['key']); continue
            if x['key'] in seen: print('dup',x['key']);continue
            seen.add(x['key']); grp(gt)['fields'].append(x)
    out.append(dict(id=pid,title=title,subtitle=sub,icon=icon,accent=accent,groups=[g for g in groups if g['fields']]))
P='../app/src/main/assets/settings.json'
json.dump(out,open(P,'w',encoding='utf8'),ensure_ascii=False,indent=1)
print({p['id']:sum(len(g['fields']) for g in p['groups']) for p in out}, len(seen)); print('catalog not placed',[r['key'] for r in cat if r['key'] not in seen]); print(len(eff-seen),'left for the all-settings page')
