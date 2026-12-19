#!/bin/sh
# Downloads the public datasets the models are trained on into ml/data (about 90 MB, not committed).
#  - UCI SMS Spam Collection (CC BY 4.0): https://archive.ics.uci.edu/dataset/228/sms+spam+collection
#  - Phishing.Database ACTIVE links (MIT), which aggregates PhishTank and other feeds
#  - Tranco top sites list (research ranking of popular domains), used for the non-phishing URLs
set -e
cd "$(dirname "$0")/data"
[ -f sms.zip ] || curl -L -o sms.zip "https://archive.ics.uci.edu/static/public/228/sms+spam+collection.zip"
[ -f phishing-links-ACTIVE.txt ] || curl -L -o phishing-links-ACTIVE.txt "https://raw.githubusercontent.com/mitchellkrogza/Phishing.Database/master/phishing-links-ACTIVE.txt"
[ -f tranco.zip ] || curl -L -o tranco.zip "https://tranco-list.eu/top-1m.csv.zip"
echo done
