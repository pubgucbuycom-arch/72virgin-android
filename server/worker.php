<?php
if (PHP_SAPI!=='cli') {http_response_code(404);exit;}
require __DIR__.'/push.php';
$dir=getenv('VIRGIN_PUSH_DIR');
$db=virginPushDb();
$lock=fopen($dir.'/worker.lock','c');
if(!$lock || !flock($lock,LOCK_EX|LOCK_NB)) exit;
$cred=json_decode(file_get_contents(getenv('GOOGLE_APPLICATION_CREDENTIALS')),true,512,JSON_THROW_ON_ERROR);
function base64url($s){return rtrim(strtr(base64_encode($s),'+/','-_'),'=');}
function pushPost($url,$body,$headers){
    $c=curl_init($url);
    curl_setopt_array($c,[CURLOPT_POST=>true,CURLOPT_POSTFIELDS=>$body,CURLOPT_HTTPHEADER=>$headers,CURLOPT_RETURNTRANSFER=>true,CURLOPT_CONNECTTIMEOUT=>5,CURLOPT_TIMEOUT=>12]);
    $raw=curl_exec($c);$code=curl_getinfo($c,CURLINFO_HTTP_CODE);curl_close($c);
    return [$code,json_decode((string)$raw,true) ?: []];
}
$db->exec('DELETE FROM jobs WHERE expires<='.time());
if(!$db->query('SELECT 1 FROM jobs WHERE due<='.time().' LIMIT 1')->fetchColumn()) exit;
$now=time();$oauth='https://oauth2.googleapis.com/token';
$jwt=base64url('{"alg":"RS256","typ":"JWT"}').'.'.base64url(json_encode(['iss'=>$cred['client_email'],'scope'=>'https://www.googleapis.com/auth/firebase.messaging','aud'=>$oauth,'iat'=>$now,'exp'=>$now+3600]));
if(!openssl_sign($jwt,$sig,$cred['private_key'],OPENSSL_ALGO_SHA256)) throw new RuntimeException('FCM credentials unavailable');
[$code,$auth]=pushPost($oauth,http_build_query(['grant_type'=>'urn:ietf:params:oauth:grant-type:jwt-bearer','assertion'=>$jwt.'.'.base64url($sig)]),['Content-Type: application/x-www-form-urlencoded']);
if($code!==200 || empty($auth['access_token'])) throw new RuntimeException('FCM authorization failed');
$endpoint='https://fcm.googleapis.com/v1/projects/'.rawurlencode($cred['project_id']).'/messages:send';
$next=$db->prepare('SELECT j.rowid AS jid,j.*,d.token,d.prefs FROM jobs j JOIN devices d ON j.device=d.id AND j.owner=d.owner WHERE due<=? AND expires>? ORDER BY due LIMIT 1');
$drop=$db->prepare('DELETE FROM jobs WHERE device=? AND owner=? AND event=?');
$until=time()+50;
while(time()<$until){
    $t=time();$next->execute([$t,$t]);$j=$next->fetch(PDO::FETCH_ASSOC);$next->closeCursor();if(!$j)break;
    $args=[$j['device'],$j['owner'],$j['event']];
    if(!in_array($j['category'],json_decode($j['prefs'],true),true)){$drop->execute($args);continue;}
    $payload=['message'=>['token'=>$j['token'],'data'=>['owner'=>$j['owner'],'event'=>$j['event'],'category'=>$j['category']],'android'=>['priority'=>'HIGH','ttl'=>max(1,$j['expires']-$t).'s']]];
    [$status,$result]=pushPost($endpoint,json_encode($payload),['Content-Type: application/json','Authorization: Bearer '.$auth['access_token']]);
    if($status===200){$drop->execute($args);continue;}
    $details=array_column($result['error']['details']??[],'errorCode');
    if(in_array('UNREGISTERED',$details,true)){
        $db->prepare('DELETE FROM devices WHERE id=? AND owner=? AND token=?')->execute([$j['device'],$j['owner'],$j['token']]);continue;
    }
    $delay=min(3600,60*(2**min(6,(int)$j['tries'])));
    $db->prepare('UPDATE jobs SET tries=tries+1,due=? WHERE device=? AND owner=? AND event=?')->execute(array_merge([time()+$delay],$args));
    if(in_array($status,[401,403,429],true))break;
}
