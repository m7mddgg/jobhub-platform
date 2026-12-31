// Sends JobHub's account emails from the Gmail account that owns this script.
// Setup steps: docs/deploy.md, "Account emails".
const SITE = 'https://jobhub-platform-liart.vercel.app';

// Each kind is one fixed message to one address, so the script is useless for sending anything else.
const RESET = {
  path: '/reset-password#',
  subject: 'Set a new JobHub password',
  text: 'Someone asked for a new password for your JobHub account.',
  button: 'Choose a new password',
  life: 'The link works once, for 30 minutes.',
  ignore: 'If this was not you, ignore this email. Your password stays the same.'
};
const CONFIRM = {
  path: '/confirm-email#',
  subject: 'Confirm your email for JobHub',
  text: 'Someone is creating a JobHub account with this email address.',
  button: 'Confirm my email',
  life: 'The link works once, for 24 hours.',
  ignore: 'If this was not you, ignore this email. No account will be created.'
};

function doPost(e) {
  const { to, token, confirm } = JSON.parse(e.postData.contents);
  const kind = confirm ? CONFIRM : RESET;
  const code = confirm || token;
  if (!/^[^\s,;<>"]+@[^\s,;<>"]+$/.test(to) || !/^[\w-]{43}$/.test(code)) return answer('refused');

  const link = SITE + kind.path + code;
  MailApp.sendEmail({
    to: to,
    name: 'JobHub',
    subject: kind.subject,
    body: kind.text + '\n\n' + kind.button + ':\n' + link + '\n\n' + kind.life + ' ' + kind.ignore,
    htmlBody: '<div style="font-family:Arial,sans-serif;font-size:16px;line-height:1.6;color:#0f172a;max-width:480px">'
      + '<p>' + kind.text + '</p>'
      + '<p><a href="' + link + '" style="display:inline-block;padding:12px 22px;background:#2563eb;color:#ffffff;'
      + 'text-decoration:none;border-radius:8px;font-weight:bold">' + kind.button + '</a></p>'
      + '<p>' + kind.life + '</p>'
      + '<p style="color:#52627b">' + kind.ignore + '</p></div>'
  });
  return answer('sent');
}

// Opening the script's address in a browser shows which version is running.
function doGet() {
  return answer('JobHub account emails, version 2');
}

function answer(text) {
  return ContentService.createTextOutput(text);
}
