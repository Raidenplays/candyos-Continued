# Switching the build server on and off automatically

Each build run starts the build server (the Google Cloud VM), builds, then stops it
again, passed or failed. You only pay for the VM while a build runs, plus a little
for its disk. Until the four repo variables below are set, nothing changes and the
server is left on.

Sign-in is keyless: GitHub proves to Google which repo is asking. No key file and
no password are stored anywhere.

## One-time setup, in Google Cloud Shell

Open console.cloud.google.com, pick the project that has `candyos-build`, and
click the Cloud Shell button (top right). Then paste:

```sh
PROJECT=$(gcloud config get-value project)
PNUM=$(gcloud projects describe "$PROJECT" --format='value(projectNumber)')
ZONE=$(gcloud compute instances list --filter=name=candyos-build --format='value(zone.basename())')
REPO=Raidenplays/candyos-Continued

gcloud services enable iamcredentials.googleapis.com sts.googleapis.com
gcloud iam workload-identity-pools create github --location=global --display-name=GitHub
gcloud iam workload-identity-pools providers create-oidc candyos \
  --location=global --workload-identity-pool=github \
  --issuer-uri=https://token.actions.githubusercontent.com \
  --attribute-mapping=google.subject=assertion.sub,attribute.repository=assertion.repository \
  --attribute-condition="assertion.repository=='$REPO'"

gcloud iam service-accounts create candyos-power --display-name="CandyOS build server power"
SA=candyos-power@$PROJECT.iam.gserviceaccount.com
# may start and stop VMs in this project (it cannot create or delete them)
gcloud iam roles create candyosPower --project="$PROJECT" --title="Start/stop VMs" \
  --permissions=compute.instances.start,compute.instances.stop,compute.instances.get,compute.zoneOperations.get
gcloud projects add-iam-policy-binding "$PROJECT" --member="serviceAccount:$SA" \
  --role="projects/$PROJECT/roles/candyosPower"
gcloud iam service-accounts add-iam-policy-binding "$SA" --role=roles/iam.workloadIdentityUser \
  --member="principalSet://iam.googleapis.com/projects/$PNUM/locations/global/workloadIdentityPools/github/attribute.repository/$REPO"

echo "GCP_WIF_PROVIDER = projects/$PNUM/locations/global/workloadIdentityPools/github/providers/candyos"
echo "GCP_SERVICE_ACCOUNT = $SA"
echo "GCP_ZONE = $ZONE"
echo "GCP_INSTANCE = candyos-build"
```

The last four lines print the values for the next step. They aren't secrets.

## Turn it on

In the GitHub repo: Settings > Secrets and variables > Actions > **Variables** tab >
New repository variable. Add the four names and values printed above.

The next build will start the server, wait about a minute for its runner to come
online, build, and switch it off. You can then stop the server yourself
(Compute Engine > candyos-build > Stop). It stays off between builds.

## Good to know

- Stopping never deletes anything. The source tree and signing keys stay on the disk.
- The runner is a system service, so it comes back by itself when the server starts.
- Only this repo can use the sign-in, and it can only start and stop VMs, not create,
  delete or change them.
- To turn it off again, delete the `GCP_WIF_PROVIDER` variable.
