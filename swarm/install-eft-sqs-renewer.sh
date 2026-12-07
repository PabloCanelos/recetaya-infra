#!/usr/bin/env bash
set -euo pipefail
account=${1:?cuenta requerida}
[[ "$account" =~ ^[0-9]{12}$ ]]
test -f /usr/local/libexec/recetaya-eft-sqs.py
install -d -m 0755 /etc/recetaya-eft
printf '%s\n' '[default]' 'credential_process = /bin/cat /run/recetaya-sqs/session.json' > /etc/recetaya-eft/aws-config
chmod 0644 /etc/recetaya-eft/aws-config
cat > /etc/tmpfiles.d/recetaya-eft-sqs.conf <<'EOF'
d /run/recetaya-eft-sqs 0750 root 10001 -
C /run/recetaya-eft-sqs/aws-config 0440 root 10001 - /etc/recetaya-eft/aws-config
EOF
systemd-tmpfiles --create /etc/tmpfiles.d/recetaya-eft-sqs.conf
cat > /etc/systemd/system/recetaya-eft-sqs.service <<EOF
[Unit]
Description=RecetaYa EFT renovar sesion STS limitada a SQS
Wants=network-online.target
After=network-online.target
[Service]
Type=oneshot
ExecStart=/usr/bin/python3 /usr/local/libexec/recetaya-eft-sqs.py $account renew
TimeoutStartSec=35
NoNewPrivileges=yes
PrivateTmp=yes
[Install]
WantedBy=multi-user.target
EOF
cat > /etc/systemd/system/recetaya-eft-sqs.timer <<'EOF'
[Unit]
Description=Renovacion automatica STS para RecetaYa EFT
[Timer]
OnActiveSec=90s
OnUnitInactiveSec=90s
AccuracySec=1s
[Install]
WantedBy=timers.target
EOF
systemctl daemon-reload
systemctl enable --now recetaya-eft-sqs.service
systemctl enable --now recetaya-eft-sqs.timer
test -s /run/recetaya-eft-sqs/session.json
systemctl is-active recetaya-eft-sqs.timer
stat -c 'archivo %a %u:%g' /run/recetaya-eft-sqs/session.json
journalctl -u recetaya-eft-sqs.service -n 10 --no-pager -o cat | grep 'STS renew OK' | tail -1
