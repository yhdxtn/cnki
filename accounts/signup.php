<?php
declare(strict_types=1);
require_once __DIR__.'/verification-mail.php';
function signup(PDO $db,array $input,string $email,string $pass,bool $issue): array {
    if (isset($input['mode']) || isset($input['recipient'])) reply(400,['message'=>'注册页面已更新，请刷新后使用自己的邮箱注册网站账号。']);
    if (strlen($email)>254 || !filter_var($email,FILTER_VALIDATE_EMAIL) || preg_match('/[\r\n<>]/',$email))
        reply(400,['message'=>'请输入你正在使用的完整邮箱地址。']);
    if (!$issue && (strlen($pass)<12 || strlen($pass)>72)) reply(400,['message'=>'请设置至少 12 个字符、最多 72 字节的网站密码。']);
    $recipient=$email;
    $secret=require '/etc/cnki-accounts/verification.php';
    $binding=hash_hmac('sha256','website-registration|'.session_id().'|'.$email,$secret['key']);
    $now=time();
    $code=(string)($input['code']??'');
    if (!$issue && !preg_match('/^\d{6}$/D',$code)) reply(400,['message'=>'请输入六位数字验证码。']);
    $db->prepare('DELETE FROM cnki_signup_codes WHERE issued_at < ? LIMIT 100')->execute([$now-86400]);
    $db->beginTransaction();
    $fail=function(int $status,string $message)use($db):never{$db->rollBack(); reply($status,['message'=>$message]);};
    if ($issue) {
        $db->prepare("INSERT INTO cnki_signup_codes(recipient,account_email,digest,binding,issued_at) VALUES (?,?,'','',0) ON DUPLICATE KEY UPDATE recipient=VALUES(recipient)")->execute([$recipient,$email]);
    }
    $q=$db->prepare('SELECT * FROM cnki_signup_codes WHERE recipient=? FOR UPDATE');
    $q->execute([$recipient]);$challenge=$q->fetch(PDO::FETCH_ASSOC);
    if ($issue && (int)$challenge['issued_at']>$now-60) $fail(429,'请等满 60 秒再重新发送。');
    if (!$issue) {
        if (!$challenge || $challenge['issued_at']<=$now-600 || $challenge['attempts']>=5 || !hash_equals($challenge['binding'],$binding))
            $fail(400,'验证码已失效，请在申请验证码的浏览器中重新发送。');
        if (!hash_equals($challenge['digest'],hash_hmac('sha256',$binding.$code,$secret['key']))) {
            $db->prepare('UPDATE cnki_signup_codes SET attempts=attempts+1 WHERE recipient=?')->execute([$recipient]);
            $db->commit();reply(400,['message'=>'验证码不正确，请查看最新一封邮件。']);
        }
    }
    $q=$db->prepare('SELECT 1 FROM cnki_site_users WHERE email=?');
    $q->execute([$email]);
    if ($q->fetchColumn()) $fail(409,'该邮箱已注册网站账号，请直接登录。');
    if ($issue) {
        $code=str_pad((string)random_int(0,999999),6,'0',STR_PAD_LEFT);
        $digest=hash_hmac('sha256',$binding.$code,$secret['key']);
        $db->prepare('UPDATE cnki_signup_codes SET account_email=?,digest=?,binding=?,issued_at=?,attempts=0 WHERE recipient=?')->execute([$email,$digest,$binding,$now,$recipient]);
        $db->commit();
        if (!sendVerification($recipient,$code,$secret['smtp'])) {
            $db->prepare('DELETE FROM cnki_signup_codes WHERE recipient=? AND digest=?')->execute([$recipient,$digest]);
            reply(503,['message'=>'验证码暂时无法发送，请稍后重试。']);
        }
        reply(200,['recipient'=>$recipient,'retryAfter'=>60]);
    }
    $db->prepare('INSERT INTO cnki_site_users(email,password_hash) VALUES (?,?)')->execute([$email,password_hash($pass,PASSWORD_BCRYPT)]);
    $id=(string)$db->lastInsertId();
    $db->prepare('DELETE FROM cnki_signup_codes WHERE recipient=?')->execute([$recipient]);
    $db->commit();
    return [$id,$email];
}
