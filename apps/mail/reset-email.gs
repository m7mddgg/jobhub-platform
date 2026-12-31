// Sends JobHub's password reset emails from the Gmail account that owns this script.
// Setup steps: docs/deploy.md, "Password reset emails".
const SITE = 'https://jobhub-platform-liart.vercel.app';

function doPost(e) {
  const { to, token } = JSON.parse(e.postData.contents);
  // One recipient and one fixed message, so the script is useless for sending anything else.
  if (!/^[^\s,;<>"]+@[^\s,;<>"]+$/.test(to) || !/^[\w-]{43}$/.test(token)) return answer('refused');

  const link = SITE + '/reset-password#' + token;
  MailApp.sendEmail({
    to: to,
    name: 'JobHub',
    subject: 'Set a new JobHub password',
    body: 'Someone asked for a new password for your JobHub account.\n\n'
      + 'Open this link to choose one. It works once, for 30 minutes:\n' + link + '\n\n'
      + 'If this was not you, ignore this email. Your password stays the same.',
    htmlBody: '<div style="font-family:Arial,sans-serif;font-size:16px;line-height:1.6;color:#0f172a;max-width:480px">'
      + '<p>Someone asked for a new password for your JobHub account.</p>'
      + '<p><a href="' + link + '" style="display:inline-block;padding:12px 22px;background:#2563eb;color:#ffffff;'
      + 'text-decoration:none;border-radius:8px;font-weight:bold">Choose a new password</a></p>'
      + '<p>The link works once, for 30 minutes.</p>'
      + '<p style="color:#52627b">If this was not you, ignore this email. Your password stays the same.</p></div>'
  });
  return answer('sent');
}

function answer(text) {
  return ContentService.createTextOutput(text);
}
