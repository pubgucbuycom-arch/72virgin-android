<?php
// Include from the existing authenticated API. The standalone URL has no handler.
function virginPushDb() {
    static $db;
    if ($db) return $db;
    $dir = realpath((string)getenv('VIRGIN_PUSH_DIR'));
    $root = realpath($_SERVER['DOCUMENT_ROOT'] ?? __DIR__);
    if (!getenv('VIRGIN_PUSH_DIR') || !$dir || ($root && ($dir === $root || strpos($dir, $root . DIRECTORY_SEPARATOR) === 0))) {
        throw new RuntimeException('Configure a private VIRGIN_PUSH_DIR');
    }
    $db = new PDO('sqlite:' . $dir . '/push.sqlite', null, null, [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION]);
    $db->exec('PRAGMA busy_timeout=5000');
    $db->exec('PRAGMA foreign_keys=ON');
    $db->exec('CREATE TABLE IF NOT EXISTS devices (id TEXT PRIMARY KEY, owner TEXT NOT NULL, token TEXT NOT NULL UNIQUE, prefs TEXT NOT NULL)');
    $db->exec('CREATE INDEX IF NOT EXISTS by_owner ON devices(owner)');
    $db->exec('CREATE TABLE IF NOT EXISTS jobs (device TEXT NOT NULL REFERENCES devices(id) ON DELETE CASCADE, owner TEXT NOT NULL, event TEXT NOT NULL, category TEXT NOT NULL, due INTEGER NOT NULL, expires INTEGER NOT NULL, tries INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(device,owner,event))');
    return $db;
}
function virginPushRegister() {
    header('Content-Type: application/json');
    header('Cache-Control: no-store');
    if (empty($_SESSION['user_id']) || ($_SERVER['HTTP_X_72VIRGIN_APP'] ?? '') !== '1') {
        http_response_code(403); echo '{}'; return;
    }
    $request = json_decode(file_get_contents('php://input', false, null, 0, 8192), true);
    $id = $request['installation'] ?? '';
    $token = $request['token'] ?? '';
    $prefs = $request['categories'] ?? null;
    $allowed = ['messages','comments','follows','likes'];
    if (!is_string($id) || !preg_match('/^[a-f0-9]{64}$/D', $id) || !is_array($prefs) ||
        count($prefs)>4 || array_filter($prefs, function($x) use ($allowed){return !in_array($x,$allowed,true);}) ||
        ($prefs && (!is_string($token) || strlen($token)<20 || strlen($token)>4096))) {
        http_response_code(400);echo '{}';return;
    }
    if ((string)($request['expected_owner'] ?? '') !== (string)$_SESSION['user_id']) {
        http_response_code(409); echo '{}'; return;
    }
    $db=virginPushDb();
    $key=hash('sha256',$id);
    $owner=(string)$_SESSION['user_id'];
    $db->beginTransaction();
    try {
        $db->prepare('DELETE FROM devices WHERE id=? AND owner<>?')->execute([$key,$owner]);
        if ($prefs) {
            $db->prepare('INSERT INTO devices(id,owner,token,prefs) VALUES(?,?,?,?) ON CONFLICT(id) DO UPDATE SET token=excluded.token,prefs=excluded.prefs')
                ->execute([$key,$owner,$token,json_encode(array_values(array_unique($prefs)))]);
        } else {
            $db->prepare('DELETE FROM devices WHERE id=?')->execute([$key]);
        }
        $db->commit();
        echo '{"ok":true}';
    } catch(Throwable $e) {
        $db->rollBack();throw $e;
    }
}
function virginPushEvent($recipient,$sender,$type,$event) {
    $types=['message'=>'messages','follow'=>'follows','like_post'=>'likes','like_comment'=>'likes','comment_post'=>'comments','reply_comment'=>'comments','reply_to_reply'=>'comments'];
    if (!getenv('VIRGIN_PUSH_DIR') || !isset($types[$type]) || (string)$recipient===(string)$sender) return;
    try {
        $db=virginPushDb();
        $q=$db->prepare('SELECT id,prefs FROM devices WHERE owner=?');
        $q->execute([(string)$recipient]);
        $add=$db->prepare('INSERT OR IGNORE INTO jobs(device,owner,event,category,due,expires) VALUES(?,?,?,?,?,?)');
        foreach($q as $row) {
            if(in_array($types[$type],json_decode($row['prefs'],true),true)) {
                $add->execute([$row['id'],(string)$recipient,(string)$event,$types[$type],time(),time()+86400]);
            }
        }
    } catch(Throwable $e) {error_log('72Virgin could not enqueue a push event');}
}
