<?php
declare(strict_types=1);
function sendVerification(string $recipient, string $code, string $password): bool {
    $boundary = 'cnki-'.bin2hex(random_bytes(16));
    $label = '=?UTF-8?B?'.base64_encode('学术写作平台').'?=';
    $headers = [
        'Date: '.date(DATE_RFC2822),
        'Message-ID: <'.bin2hex(random_bytes(16)).'@cnki.help>',
        "From: $label <noreply@cnki.help>", "To: <$recipient>",
        'Subject: =?UTF-8?B?'.base64_encode('学术写作平台 · 注册验证码').'?=',
        'Auto-Submitted: auto-generated', 'MIME-Version: 1.0',
        'Content-Type: multipart/alternative; boundary="'.$boundary.'"'
    ];
    $plain = "你的注册验证码是 $code ，10 分钟内有效。请回到 cnki.help 注册页面输入。\n如非本人操作，可忽略这封邮件。";
    $html = <<<HTML
<!doctype html><html lang="zh-CN"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>注册验证码</title></head>
<body style="margin:0;background:#edf2f8;color:#172c45;font-family:Arial,'Microsoft YaHei',sans-serif">
<div style="display:none;max-height:0;overflow:hidden;opacity:0">请回到注册页面输入六位验证码，有效期为十分钟。</div>
<table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background:#edf2f8"><tr><td align="center" style="padding:32px 12px">
<table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="max-width:480px;background:#ffffff;border:1px solid #d6e0ec;border-radius:14px;overflow:hidden">
<tr><td style="background:#173960;padding:18px 26px;color:#ffffff;font-size:16px;font-weight:bold">学术写作与演示平台</td></tr>
<tr><td style="padding:26px">
<h1 style="margin:0 0 12px;font-size:24px;line-height:1.4;color:#172c45">验证你的邮箱</h1>
<p style="margin:0 0 18px;font-size:15px;line-height:1.8;color:#42566e">请在官网注册页面输入以下六位验证码。</p>
<table role="presentation" width="100%" cellspacing="0" cellpadding="0"><tr><td align="center" style="padding:17px 4px;background:#edf4fc;border:1px solid #d0deee;border-radius:8px;color:#163e70;font-family:Consolas,monospace;font-size:36px;font-weight:bold;letter-spacing:5px">$code</td></tr></table>
<p style="margin:16px 0 0;color:#47596d;font-size:14px;line-height:1.7">验证码在 <strong>10 分钟</strong>内有效。重新发送后，请使用最新一封。</p></td></tr>
<tr><td style="padding:16px 26px;border-top:1px solid #e3eaf1;font-size:12px;line-height:1.7;color:#586b80">如果你没有申请注册，可以忽略此邮件。请勿向他人透露验证码。</td></tr>
</table></td></tr></table></body></html>
HTML;
    $parts=[];
    foreach (['plain'=>$plain,'html'=>$html] as $type=>$content) {
        $parts[]="--$boundary\r\nContent-Type: text/$type; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n".chunk_split(base64_encode($content));
    }
    $wire=implode("\r\n",$headers)."\r\n\r\n".implode('',$parts)."--$boundary--\r\n";
    $stream=fopen('php://temp','w+b');
    fwrite($stream,$wire); rewind($stream);
    $c=curl_init('smtp://cnki.help:587');
    curl_setopt_array($c,[CURLOPT_RESOLVE=>['cnki.help:587:127.0.0.1'],CURLOPT_USE_SSL=>CURLUSESSL_ALL,
        CURLOPT_USERNAME=>'noreply@cnki.help',CURLOPT_PASSWORD=>$password,CURLOPT_MAIL_FROM=>'<noreply@cnki.help>',
        CURLOPT_MAIL_RCPT=>['<'.$recipient.'>'], CURLOPT_UPLOAD=>true,CURLOPT_INFILE=>$stream,CURLOPT_INFILESIZE=>strlen($wire),
        CURLOPT_RETURNTRANSFER=>true,CURLOPT_CONNECTTIMEOUT=>5,CURLOPT_TIMEOUT=>18]);
    $ok=curl_exec($c)!==false && curl_getinfo($c,CURLINFO_RESPONSE_CODE)===250;
    if (!$ok) error_log('cnki signup SMTP error '.curl_errno($c).' response '.curl_getinfo($c,CURLINFO_RESPONSE_CODE));
    curl_close($c); fclose($stream);
    return $ok;
}

