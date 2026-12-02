<?php
declare(strict_types=1);
header('Cache-Control: no-store');
header('Content-Type: application/json; charset=utf-8');
function reply(int $status, array $data=[]): never {
    http_response_code($status);
    echo json_encode($data, JSON_UNESCAPED_UNICODE);
    exit;
}
ini_set('session.use_strict_mode', '1');
session_name('__Host-cnki');
session_set_cookie_params(['path'=>'/', 'secure'=>true,'httponly'=>true,'samesite'=>'Lax']);
session_start();
$path = $_SERVER['CNKI_ACTION'] ?? '';
$id = $_SESSION['id'] ?? null;
$admin = $id === 'admin';
if ($path === 'guard' || $path === 'admin') {
    session_write_close();
    if (!$id) reply(401);
    if ($path === 'admin' && !$admin) reply(403);
    header('X-Cnki-Owner: '.$id);
    reply(200);
}
if ($path === 'me') {
    $email = $_SESSION['email'] ?? null;
    session_write_close();
    reply(200, ['email'=>$email,'admin'=>$admin]);
}
if ($_SERVER['REQUEST_METHOD'] !== 'POST') reply(405);
if (($_SERVER['HTTP_ORIGIN'] ?? '') !== 'https://cnki.help') reply(403);
if ($path === 'logout') {
    $_SESSION=[];
    session_destroy();
    setcookie('__Host-cnki','',['expires'=>time()-3600,'path'=>'/','secure'=>true,'httponly'=>true,'samesite'=>'Lax']);
    reply(200);
}
$input=json_decode(file_get_contents('php://input'),true);
$name=strtolower(trim((string)($input['email'] ?? $input['name'] ?? '')));
$pass=(string)($input['password'] ?? '');
if ($path!=='code' && (strlen($pass)>72 || $pass==='')) reply(400,['message'=>'密码长度无效']);
$config=require '/etc/cnki-accounts/config.php';
$db=new PDO('mysql:unix_socket=/var/run/mysqld/mysqld.sock;dbname=cnki_academic;charset=utf8mb4','cnki_accounts',$config['db'],[PDO::ATTR_ERRMODE=>PDO::ERRMODE_EXCEPTION,PDO::ATTR_EMULATE_PREPARES=>false]);
if ($path === 'register' || $path === 'code') {
    require __DIR__.'/signup.php';
    try { [$id,$email]=signup($db,$input,$name,$pass,$path==='code'); }
    catch(PDOException $e) {
        if ($db->inTransaction()) $db->rollBack();
        if ($e->getCode()==='23000') reply(409,['message'=>'该邮箱已注册网站账号，请直接登录。']);
        error_log('cnki signup database failure '.$e->getCode());
        reply(503,['message'=>'注册服务暂时不可用，请稍后重试。']);
    }
} elseif ($path === 'login') {
    if ($name==='421315170') {
        if (!hash_equals($config['admin'],crypt($pass,$config['admin']))) reply(401,['message'=>'账号或密码错误']);
        $id='admin';$email='421315170';
    } else {
        $email=$name;
        $stmt=$db->prepare('SELECT id,password_hash FROM cnki_site_users WHERE email=?');
        $stmt->execute([$email]);$row=$stmt->fetch(PDO::FETCH_ASSOC);
        $validPassword=password_verify($pass,$row['password_hash'] ?? '$2y$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2uheWG/igi.');
        if (!$row || !$validPassword) reply(401,['message'=>'账号或密码错误']);
        $id=(string)$row['id'];
    }
} else reply(404);
session_regenerate_id(true);
$_SESSION=['id'=>$id,'email'=>$email];
reply(200,['email'=>$email,'admin'=>$id==='admin']);
