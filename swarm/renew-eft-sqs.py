#!/usr/bin/env python3
import datetime
import hashlib
import hmac
import json
import os
import pathlib
import sys
import tempfile
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET

REGION = "us-east-1"
HOST = "sts.us-east-1.amazonaws.com"
METADATA = "http://169.254.169.254/latest"
DEST = pathlib.Path("/run/recetaya-eft-sqs/session.json")

def fetch(request):
    with urllib.request.urlopen(request, timeout=8) as response:
        return response.read()

def session(account):
    token = fetch(urllib.request.Request(METADATA+"/api/token", method="PUT",
        headers={"X-aws-ec2-metadata-token-ttl-seconds":"60"})).decode()
    def imds(path):
        return fetch(urllib.request.Request(METADATA+path, headers={"X-aws-ec2-metadata-token":token}))
    base = "/meta-data/iam/security-credentials/"
    if imds(base).decode().strip() != "LabRole":
        raise ValueError("Perfil distinto de LabRole")
    document = json.loads(imds("/dynamic/instance-identity/document"))
    if document["accountId"] != account or document["region"] != REGION:
        raise ValueError("Instancia fuera de la cuenta o región autorizada")
    credentials = json.loads(imds(base+"LabRole"))
    if credentials["Code"] != "Success":
        raise ValueError("Perfil no disponible")
    queue = f"arn:aws:sqs:{REGION}:{account}:recetaya-reservas-prueba"
    policy = json.dumps({"Version":"2012-10-17","Statement":[{"Effect":"Allow","Action":"sqs:SendMessage","Resource":queue}]},separators=(",",":"))
    now = datetime.datetime.now(datetime.timezone.utc)
    parent_expiration = datetime.datetime.fromisoformat(credentials["Expiration"].replace("Z","+00:00"))
    duration = min(900,int((parent_expiration-now).total_seconds())-15)
    if duration < 180:
        raise ValueError("La sesión de instancia está próxima a expirar")
    body = urllib.parse.urlencode({"Action":"GetScopedCredentials","Version":"2011-06-15",
        "DurationSeconds":str(duration),"Policy":policy,"ScopedSessionDescription":"RecetaYa EFT productor SQS"}).encode()
    stamp = now.strftime("%Y%m%dT%H%M%SZ")
    day = stamp[:8]
    headers = {"content-type":"application/x-www-form-urlencoded","host":HOST,
        "x-amz-date":stamp,"x-amz-security-token":credentials["Token"]}
    signed = ";".join(sorted(headers))
    canonical = "".join(f"{k}:{headers[k]}\n" for k in sorted(headers))
    digest = lambda data: hashlib.sha256(data).hexdigest()
    sign = lambda key,value: hmac.new(key,value.encode(),hashlib.sha256).digest()
    scope = f"{day}/{REGION}/sts/aws4_request"
    request = "\n".join(["POST","/","",canonical,signed,digest(body)])
    key = ("AWS4"+credentials["SecretAccessKey"]).encode()
    for part in (day,REGION,"sts","aws4_request"):
        key = sign(key,part)
    signature = sign(key,"\n".join(["AWS4-HMAC-SHA256",stamp,scope,digest(request.encode())])).hex()
    headers["authorization"] = f"AWS4-HMAC-SHA256 Credential={credentials['AccessKeyId']}/{scope}, SignedHeaders={signed}, Signature={signature}"
    result = ET.fromstring(fetch(urllib.request.Request("https://"+HOST+"/",data=body,headers=headers)))
    if result.findtext(".//{*}ScopedPoliciesCount") != "1":
        raise ValueError("Número de capas STS inesperado")
    node = result.find(".//{*}Credentials")
    response = {"Version":1,**{name:node.findtext("{*}"+name) for name in ("AccessKeyId","SecretAccessKey","SessionToken","Expiration")}}
    if not all(response.values()):
        raise ValueError("Credencial STS incompleta")
    return response

def renew(value):
    fd, temp = tempfile.mkstemp(dir=DEST.parent)
    try:
        with os.fdopen(fd,"w") as stream:
            json.dump(value,stream)
        os.chown(temp,0,10001)
        os.chmod(temp,0o440)
        os.replace(temp,DEST)
    finally:
        if os.path.exists(temp):
            os.unlink(temp)

def main():
    account, mode = sys.argv[1:]
    if not account.isdecimal() or len(account) != 12 or mode not in ("probe","renew"):
        return 2
    try:
        value = session(account)
        if mode == "renew":
            renew(value)
        print(f"STS {mode} OK; alcance una cola SendMessage; expira {value['Expiration']}")
    except urllib.error.HTTPError as error:
        code = "Unknown"
        try:
            code = ET.fromstring(error.read()).findtext(".//{*}Code") or code
        except ET.ParseError:
            pass
        print(f"STS/IMDS HTTP {error.code}: {code}",file=sys.stderr)
        return 1
    except Exception as error:
        print(f"Renovacion no disponible: {type(error).__name__}",file=sys.stderr)
        return 1
    return 0

if __name__ == "__main__":
    sys.exit(main())
