/* Run on your own trusted workstation with Firebase Admin credentials.
   Usage: node scripts/grant-admin.js admin@example.com
   NEVER store a service account private key in this repository or APK. */
"use strict";
// Dependencies are installed under functions/, not at repository root.\nconst admin=require("../functions/node_modules/firebase-admin");
const email=process.argv[2];
if(!email||!email.includes("@")){
  console.error("Usage: node scripts/grant-admin.js <firebase-admin-email>");
  process.exit(2);
}
admin.initializeApp({credential:admin.credential.applicationDefault()});
(async()=>{
  const account=await admin.auth().getUserByEmail(email);
  await admin.auth().setCustomUserClaims(account.uid,{
    ...(account.customClaims||{}),
    announcementsAdmin:true,
    username:"nhwarner"
  });
  console.log("Enabled nhwarner announcements permission for Firebase UID:",account.uid);
  console.log("Sign out/in on Android to refresh the claims.");
})().catch(e=>{console.error(e);process.exitCode=1;});
