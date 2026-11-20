"use strict";

const {onCall,HttpsError}=require("firebase-functions/v2/https");
const {initializeApp}=require("firebase-admin/app");
const {getFirestore,FieldValue}=require("firebase-admin/firestore");
const {getMessaging}=require("firebase-admin/messaging");
initializeApp();

const TOPIC="72virgin_announcements";
function str(value,max,name,required=false){
  if(typeof value!=="string")throw new HttpsError("invalid-argument",name+" must be text");
  const s=value.trim();
  if((required&&!s)||s.length>max)
    throw new HttpsError("invalid-argument",name+" must be 1-"+max+" characters");
  return s;
}
function url(v,name){
  const s=str(v,1000,name);
  if(!s)return "";
  try{
    const u=new URL(s);
    if(u.protocol!=="https:"||!u.hostname)
      throw new Error("https only");
    return u.href;
  }catch(_){throw new HttpsError("invalid-argument",name+" must be a valid https URL");}
}

// Callable functions require a genuine Firebase Authentication token.
// The admin custom claim is assigned using privileged Firebase Admin SDK,
// NEVER by the Android APK or by trusting an editable username field.
exports.publishAnnouncement=onCall({
  region:"us-central1",
  maxInstances:10,
  timeoutSeconds:30,
  cors:true
},async(request)=>{
  if(!request.auth||request.auth.token.announcementsAdmin!==true||
     request.auth.token.username!=="nhwarner"){
    throw new HttpsError("permission-denied","Verified 72Virgin administrator access required");
  }
  const payload=request.data||{};
  const title=str(payload.title,140,"title",true);
  const body=str(payload.body,6000,"message",true);
  const link=url(payload.url||"","url");
  const downloadUrl=url(payload.downloadUrl||"","downloadUrl");
  const downloadLabel=str(payload.downloadLabel||"",70,"downloadLabel");
  if(!downloadUrl&&downloadLabel)
    throw new HttpsError("invalid-argument","Download button requires an https download URL");
  const record={
    title,body,url:link,downloadUrl,
    downloadLabel:downloadLabel||"Download",
    publishedAt:FieldValue.serverTimestamp(),
    publisher:"nhwarner"
  };
  const doc=await getFirestore().collection("appAnnouncements").add(record);
  let pushSent=false;
  try{
    await getMessaging().send({
      topic:TOPIC,
      data:{
        category:"announcement",
        id:doc.id,
        title:title.slice(0,140),
        preview:body.replace(/\s+/g," ").slice(0,180)
      },
      android:{priority:"high"}
    });
    pushSent=true;
  }catch(err){
    console.error("Announcement stored but FCM topic send failed",doc.id,err);
  }
  return {success:true,id:doc.id,pushSent};
});
