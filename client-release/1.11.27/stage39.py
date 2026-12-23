#!/usr/bin/env python3
import argparse,hashlib,json,pathlib,struct,zipfile
P=pathlib.Path(__file__).resolve().parent
S=lambda b:hashlib.sha256(b).hexdigest()
BASE_SHA='c5e45efe950e6b35354ecdc871476aec8e16328a31fb536330159e91e772d6bd'
QA_SHA='a8ea41eee6f3e1cd59f0cac86e8fd88b49e9f275b367168a18a406204cc7ec09'
assert S((P/'release38-public.jar').read_bytes())==BASE_SHA
assert S((P/'TEST-ONLY-Frontier-V91-Preview-Pinned-QuestSync.jar').read_bytes())==QA_SHA
base=zipfile.ZipFile(P/'release38-public.jar'); qa=zipfile.ZipFile(P/'TEST-ONLY-Frontier-V91-Preview-Pinned-QuestSync.jar')
# Explicit reviewed allowlist. No wholesale TEST-ONLY jar copy. Wardrobe and migrations source-compiled.
renderer={'Avatar.class','Avatar$BoneBox.class','Avatar$BoneHalf.class','Avatar$ExactTraveler.class','Avatar$PinBlock.class','Avatar$PreviewMesh.class','Avatar$V.class','Avatar$SeasonMesh.class','art/wardrobe/preview/bone_wings.bwn.gz','art/wardrobe/preview/mitten_v31.png','art/wardrobe/preview/mitten_v31_classic.bin','art/wardrobe/preview/mitten_v31_slim.bin'}
managed={"managed-quests/chapters/"+i+".snbt" for i in ['frontier22_a','frontier22_e','frontier22_m','frontier22_p','frontier22_t','frontier22_x','frontier_archive','frontier_field_aether','frontier_field_ars_nouveau','frontier_field_create','frontier_field_hexalia','frontier_field_occultism','frontier_field_sons_of_sins','frontier_field_thaumaturge','frontier_field_witchery']}|{'managed-quests/lang/en_us.snbt','managed-quests/lang/ru_ru.snbt','managed-quests/manifest.json'}
compiled={'LauncherUpdates.class','LauncherUpdates$Release.class','Library.class','DirectGame.class','ManagedQuestMigration.class','PinnedModConfig.class','Wardrobe.class',*(f'Wardrobe${i}.class' for i in range(1,7)),'Wardrobe$Gateway.class','Wardrobe$Sample.class'}
assert set(qa.namelist())-set(base.namelist())==renderer-set(base.namelist())|managed|{'ManagedQuestMigration.class','PinnedModConfig.class'}
assert base.read('release.cer')==qa.read('release.cer')

def version_utf8(b):
    # Keep exact public CommunityTools class. Only UTF-8 constant-pool occurrences identical-length version text.
    raw=bytearray(b); count=struct.unpack_from('>H',raw,8)[0]; i=1;p=10;changed=0
    while i<count:
        t=raw[p];p+=1
        if t==1:
            l=struct.unpack_from('>H',raw,p)[0];p+=2;s=bytes(raw[p:p+l]);p+=l
            if b'1.11.26' in s:
                x=s.replace(b'1.11.26',b'1.11.27');assert len(x)==l;raw[p-l:p]=x;changed+=s.count(b'1.11.26')
        elif t in (3,4):p+=4
        elif t in (5,6):p+=8;i+=1
        elif t in (7,8,16,19,20):p+=2
        elif t in (9,10,11,12,17,18):p+=4
        elif t==15:p+=3
        else:raise ValueError(t)
        i+=1
    assert changed==1
    return bytes(raw)

def assemble(gamejar,index,output,final):
    gb=gamejar.read_bytes(); newsha=S(gb); ij=json.loads(index.read_bytes()); entry=ij['files']['mods/woidwatch-wardrobe.jar'];assert entry['sha256']==newsha
    if final: assert newsha!='5f969c7a811ae6801d03e66914449797b64f1f20a590597da6220fc727235e98','Old game JAR cannot enter final build39'
    data={n:base.read(n) for n in base.namelist()}; provenance={}
    for n in sorted(renderer|managed):data[n]=qa.read(n);provenance[n]='exact verified V91 renderer or managed quests'
    for n in sorted(compiled):data[n]=(P/'compile39'/n).read_bytes();provenance[n]='compiled source src39'
    data['CommunityTools.class']=version_utf8(base.read('CommunityTools.class'));provenance['CommunityTools.class']='public class UTF-8 constant-pool version 1.11.26->1.11.27 only'
    data['woidwatch-wardrobe.jar']=gb;provenance['woidwatch-wardrobe.jar']='explicit external gamejar matches supplied index SHA'
    assert data['AccountPanel.class']==base.read('AccountPanel.class') and b'https://accounts.noboredgames.win' in data['AccountPanel.class']
    assert data['release.cer']==base.read('release.cer')
    assert not any(b'1.11.26' in b for n,b in data.items() if n.endswith('.class'))
    assert not any(n.endswith('Qa.class') or n.startswith('qa/') for n in data)
    for n in managed:
      if n!='managed-quests/manifest.json':assert S(data[n]) in data['managed-quests/manifest.json'].decode()
    with zipfile.ZipFile(output,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=9) as z:
      for n,b in data.items():
        zi=zipfile.ZipInfo(n,date_time=(2026,12,23,0,0,0));zi.compress_type=zipfile.ZIP_DEFLATED;z.writestr(zi,b)
    with zipfile.ZipFile(output) as z:assert z.testzip() is None
    changes=[]
    for n,b in data.items():
      before=base.read(n) if n in base.namelist() else None
      if before!=b:
        assert n in provenance
        changes.append({'entry':n,'origin':provenance[n],'old_sha256':S(before) if before else None,'new_sha256':S(b),'bytes':len(b)})
    out={'final_gamejar':final,'unsigned_staging':True,'build':39,'version':'1.11.27','base_sha256':BASE_SHA,'v91_qa_source_sha256':QA_SHA,'game_sha256':newsha,'index_sha256':S(index.read_bytes()),'jar_sha256':S(output.read_bytes()),'jar_bytes':output.stat().st_size,'entries':len(data),'changes':changes,'release_cer_sha256':S(data['release.cer']),'preserved_public_accountpanel_sha256':S(data['AccountPanel.class'])}
    output.with_suffix('.audit.json').write_text(json.dumps(out,ensure_ascii=False,indent=2));print(json.dumps({k:v for k,v in out.items() if k!='changes'},indent=2));print('changed entries',len(changes))
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('--gamejar',type=pathlib.Path,required=True);p.add_argument('--index',type=pathlib.Path,required=True);p.add_argument('--output',type=pathlib.Path,required=True);p.add_argument('--final-gamejar',action='store_true');a=p.parse_args();assemble(a.gamejar,a.index,a.output,a.final_gamejar)
