# OpenHands Cloud — Daftar Endpoint API

Sumber: `https://app.all-hands.dev/openapi.json` (OpenAPI 3.1.0, versi server `1.116.2`).

Total: **400 operation** pada **312 path**, dikelompokkan per tag. Kunci API hanya diperlukan untuk memanggil endpoint; spesifikasi ini publik. Kunci yang tersedia di proyek ini sudah diuji dan menjawab `200` pada `/api/v1/users/me`, `/api/v1/app-conversations/count`, `/api/agent-profiles`, `/api/v1/settings`, dan `/api/billing/credits`.

## Ringkasan per tag

| Tag | Jumlah |
| --- | ---: |
| - | 58 |
| Admin | 68 |
| Agent Profiles | 11 |
| Analytics | 1 |
| Audit Log | 3 |
| Billing | 7 |
| Config | 3 |
| Conversations | 24 |
| Events | 3 |
| Git | 6 |
| IDP | 11 |
| Keys | 8 |
| License | 5 |
| MCP | 4 |
| Model Catalog | 4 |
| Model Catalog (deprecated) | 4 |
| OAuth v2 | 9 |
| Org Canvas Apps | 9 |
| Org MCP Servers | 6 |
| Org Sandbox Access | 2 |
| Org Secrets | 7 |
| Organization Model Routers | 7 |
| Organization Profiles | 6 |
| Organization Provider Connections | 4 |
| Orgs | 36 |
| Pending Messages | 1 |
| Quota | 3 |
| Release | 1 |
| SAML | 3 |
| Sandbox | 11 |
| Secrets | 8 |
| Service | 8 |
| Service Accounts | 13 |
| Settings | 10 |
| Sharing | 6 |
| Skills | 3 |
| Status | 3 |
| Tools | 1 |
| User | 4 |
| Webhooks | 5 |
| Worklogs | 14 |

## Semua endpoint

### - (58)

| Method | Path | Ringkasan |
| --- | --- | --- |
| POST | `/api/accept_tos` | Accept Tos |
| POST | `/api/authenticate` | Authenticate |
| POST | `/api/email` | Update Email |
| PUT | `/api/email/resend` | Resend Email Verification |
| GET | `/api/email/verified` | Verified Email |
| POST | `/api/keycloak/link-context` | Keycloak Link Context |
| POST | `/api/logout` | Logout |
| GET | `/api/organizations/members/invite/accept` | Accept Invitation Redirect |
| POST | `/api/organizations/members/invite/accept` | Accept Invitation |
| GET | `/api/organizations/{org_id}/members/invite` | List Pending Invitations |
| POST | `/api/organizations/{org_id}/members/invite` | Create Invitation |
| DELETE | `/api/organizations/{org_id}/members/invite/{invitation_id}` | Revoke Invitation |
| GET | `/api/users/app` | Get User App Settings |
| POST | `/api/users/app` | Update User App Settings |
| GET | `/api/v1/webhooks/trajectories/{conversation_id}/{capture_id}` | Get Acked Through |
| POST | `/api/v1/webhooks/trajectories/{conversation_id}/{capture_id}` | Post Rows |
| GET | `/external-mcp/consent` | Consent Page |
| POST | `/external-mcp/consent` | Submit Consent |
| POST | `/integration/azure-devops/events` | Azure Devops Events |
| GET | `/integration/azure-devops/organizations` | Get Azure Devops Organizations |
| POST | `/integration/azure-devops/reinstall-webhook` | Reinstall Azure Devops Webhook |
| GET | `/integration/azure-devops/resources` | Get Azure Devops Resources |
| POST | `/integration/azure-devops/uninstall-webhook` | Uninstall Azure Devops Webhook |
| POST | `/integration/bitbucket-dc/connections/{connection_id}/events` | Bitbucket Dc Connection Events |
| POST | `/integration/bitbucket-dc/enroll-webhook` | Enroll Bitbucket Dc Webhook |
| POST | `/integration/bitbucket-dc/reinstall-webhook` | Reinstall Bitbucket Dc Webhook |
| GET | `/integration/bitbucket-dc/resources` | Get Bitbucket Dc Resources |
| POST | `/integration/bitbucket-dc/uninstall-webhook` | Uninstall Bitbucket Dc Webhook |
| PATCH | `/integration/bitbucket-dc/webhook-id` | Update Bitbucket Dc Webhook Id |
| POST | `/integration/bitbucket/events` | Bitbucket Events |
| POST | `/integration/github/events` | Github Events |
| POST | `/integration/gitlab/events` | Gitlab Events |
| POST | `/integration/gitlab/reinstall-webhook` | Reinstall Gitlab Webhook |
| GET | `/integration/gitlab/resources` | Get Gitlab Resources |
| GET | `/integration/jira/callback` | Jira Callback |
| POST | `/integration/jira/events` | Jira Events |
| POST | `/integration/jira/workspaces` | Create Jira Workspace |
| GET | `/integration/jira/workspaces/link` | Get Current Workspace Link |
| POST | `/integration/jira/workspaces/link` | Create Workspace Link |
| GET | `/integration/jira/workspaces/status` | Get Jira Instance Status |
| POST | `/integration/jira/workspaces/unlink` | Unlink Workspace |
| GET | `/integration/jira/workspaces/validate/{workspace_name}` | Validate Workspace Integration |
| POST | `/oauth/device/authorize` | Device Authorization |
| POST | `/oauth/device/token` | Device Token |
| POST | `/oauth/device/verify-authenticated` | Device Verification Authenticated |
| GET | `/oauth/github/callback` | Github Dummy Callback |
| GET | `/oauth/keycloak/callback` | Keycloak Callback |
| GET | `/oauth/keycloak/offline/callback` | Keycloak Offline Callback |
| GET | `/ready` | Is Ready |
| GET | `/saas` | Is Saas |
| GET | `/slack/install` | Install |
| GET | `/slack/install-callback` | Install Callback |
| GET | `/slack/keycloak-callback` | Keycloak Callback |
| GET | `/slack/link-callback` | Link Callback |
| POST | `/slack/on-event` | On Event |
| POST | `/slack/on-form-interaction` | On Form Interaction |
| POST | `/slack/on-options-load` | On Options Load |
| GET | `/slack/status` | Get Slack Status |

### Admin (68)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/admin/audit-events` | List Instance Audit Events |
| GET | `/api/admin/audit-events/export` | Export Instance Audit Events |
| GET | `/api/admin/audit-log-retention` | Get Audit Log Retention |
| PUT | `/api/admin/audit-log-retention` | Update Audit Log Retention |
| GET | `/api/admin/automation-deployment-timeouts` | Get Automation Deployment Timeouts |
| GET | `/api/admin/directory/users` | List Admin Users |
| DELETE | `/api/admin/directory/users/{user_id}` | Delete Admin User |
| GET | `/api/admin/directory/users/{user_id}` | Get Admin User |
| PATCH | `/api/admin/directory/users/{user_id}` | Update Admin User Status |
| POST | `/api/admin/directory/users/{user_id}/groups` | Update Admin User Groups |
| GET | `/api/admin/feature-flags` | List Flags |
| POST | `/api/admin/feature-flags` | Create Flag |
| DELETE | `/api/admin/feature-flags/{key}` | Delete Flag |
| GET | `/api/admin/feature-flags/{key}` | Get Flag |
| PATCH | `/api/admin/feature-flags/{key}` | Update Flag |
| POST | `/api/admin/feature-flags/{key}/evaluate` | Evaluate Flag |
| POST | `/api/admin/feature-flags/{key}/rules` | Create Rule |
| DELETE | `/api/admin/feature-flags/{key}/rules/{rule_id}` | Delete Rule |
| GET | `/api/admin/gitlab-relay/organizations` | List Gitlab Relay Organizations |
| DELETE | `/api/admin/gitlab-relay/organizations/{org_id}` | Exclude Gitlab Relay Organization |
| PUT | `/api/admin/gitlab-relay/organizations/{org_id}` | Include Gitlab Relay Organization |
| GET | `/api/admin/instance-settings` | Get Instance Settings |
| PATCH | `/api/admin/instance-settings` | Update Instance Settings |
| GET | `/api/admin/oauth-providers` | List Oauth Providers |
| POST | `/api/admin/oauth-providers` | Create Oauth Provider |
| POST | `/api/admin/oauth-providers/saml-metadata-preview` | Preview Saml Metadata |
| DELETE | `/api/admin/oauth-providers/{provider_id}` | Delete Oauth Provider |
| GET | `/api/admin/oauth-providers/{provider_id}` | Get Oauth Provider |
| PATCH | `/api/admin/oauth-providers/{provider_id}` | Update Oauth Provider |
| GET | `/api/admin/oauth-providers/{provider_id}/users` | List Auth Provider Users |
| PATCH | `/api/admin/oauth-providers/{provider_id}/users/{link_id}` | Update Auth Provider User |
| GET | `/api/admin/operational-settings` | Get Operational Settings |
| PATCH | `/api/admin/operational-settings` | Patch Operational Settings |
| GET | `/api/admin/organizations` | List Admin Organizations |
| DELETE | `/api/admin/organizations/{org_id}` | Delete Admin Organization |
| PATCH | `/api/admin/organizations/{org_id}` | Update Admin Organization Status |
| DELETE | `/api/admin/organizations/{org_id}/sandbox-access` | Reset Admin Organization Sandbox Access |
| GET | `/api/admin/proxy-allowlist` | List Allowlist Entries |
| POST | `/api/admin/proxy-allowlist` | Create Allowlist Entry |
| DELETE | `/api/admin/proxy-allowlist/{entry_id}` | Delete Allowlist Entry |
| PUT | `/api/admin/proxy-allowlist/{entry_id}` | Update Allowlist Entry |
| PUT | `/api/admin/quota/orgs/{org_id}/quota` | Set Org Quota |
| GET | `/api/admin/quota/requests` | List Pending Quota Requests |
| POST | `/api/admin/quota/requests/{request_id}/approve` | Approve Quota Request |
| POST | `/api/admin/quota/requests/{request_id}/reject` | Reject Quota Request |
| GET | `/api/admin/quota/users/{user_id}/quota` | Get User Quota |
| PUT | `/api/admin/quota/users/{user_id}/quota` | Set User Quota |
| GET | `/api/admin/setup-state` | Get Setup State |
| PATCH | `/api/admin/setup-state` | Update Setup State |
| GET | `/api/admin/super-admins` | List Super Admins |
| POST | `/api/admin/super-admins` | Grant Super Admin |
| GET | `/api/admin/super-admins/me` | Get My Super Admin Status |
| DELETE | `/api/admin/super-admins/{user_id}` | Revoke Super Admin |
| GET | `/api/admin/users` | List All Users |
| GET | `/api/admin/users/count` | Count All Users |
| DELETE | `/api/admin/users/{user_id}` | Delete User |
| POST | `/api/admin/users/{user_id}/disable` | Disable User |
| POST | `/api/admin/users/{user_id}/enable` | Enable User |
| GET | `/api/admin/warm-runtimes` | List Warm Runtimes |
| POST | `/api/admin/warm-runtimes` | Create Warm Runtime |
| GET | `/api/admin/warm-runtimes/egress-groups` | List Egress Groups |
| DELETE | `/api/admin/warm-runtimes/{name}` | Delete Warm Runtime |
| PUT | `/api/admin/warm-runtimes/{name}` | Update Warm Runtime |
| GET | `/api/admin/warm-runtimes/{name}/access` | Get Warm Runtime Access |
| PUT | `/api/admin/warm-runtimes/{name}/access` | Update Warm Runtime Access |
| POST | `/api/admin/warm-runtimes/{name}/test` | Start Warm Runtime Test |
| DELETE | `/api/admin/warm-runtimes/{name}/test/{test_id}` | Stop Warm Runtime Test |
| GET | `/api/admin/warm-runtimes/{name}/test/{test_id}` | Get Warm Runtime Test |

### Agent Profiles (11)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/agent-profiles` | List Agent Profiles |
| GET | `/api/agent-profiles/launch-options` | Get Agent Profile Launch Options |
| DELETE | `/api/agent-profiles/{name}` | Delete Agent Profile |
| GET | `/api/agent-profiles/{name}` | Get Agent Profile |
| POST | `/api/agent-profiles/{name}` | Save Agent Profile |
| POST | `/api/agent-profiles/{name}/materialize` | Materialize Agent Profile |
| POST | `/api/agent-profiles/{name}/rename` | Rename Agent Profile |
| POST | `/api/agent-profiles/{profile_id}/activate` | Activate Agent Profile |
| POST | `/api/agent-profiles/{profile_id}/deactivate` | Deactivate Agent Profile |
| DELETE | `/api/agent-profiles/{profile_id}/org-default` | Clear Org Default Agent Profile |
| POST | `/api/agent-profiles/{profile_id}/org-default` | Set Org Default Agent Profile |

### Analytics (1)

| Method | Path | Ringkasan |
| --- | --- | --- |
| POST | `/api/analytics/events` | Track Frontend Event |

### Audit Log (3)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/organizations/{org_id}/audit-events` | List Audit Events |
| GET | `/api/organizations/{org_id}/audit-events/export` | Export Audit Events |
| GET | `/api/organizations/{org_id}/audit-events/secrets` | List Org Secret Audit Summaries |

### Billing (7)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/billing/cancel` | Cancel Callback |
| POST | `/api/billing/create-checkout-session` | Create Checkout Session |
| POST | `/api/billing/create-customer-setup-session` | Create Customer Setup Session |
| GET | `/api/billing/credits` | Get Credits |
| POST | `/api/billing/has-payment-method` | Has Payment Method |
| GET | `/api/billing/subscription-access` | Get Subscription Access |
| GET | `/api/billing/success` | Success Callback |

### Config (3)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/v1/config/models/search` | Search Models |
| GET | `/api/v1/config/providers/search` | Search Providers |
| GET | `/api/v1/web-client/config` | Get Web Client Config |

### Conversations (24)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/v1/app-conversations` | Batch Get App Conversations |
| POST | `/api/v1/app-conversations` | Start App Conversation |
| GET | `/api/v1/app-conversations/count` | Count App Conversations |
| GET | `/api/v1/app-conversations/search` | Search App Conversations |
| GET | `/api/v1/app-conversations/start-tasks` | Batch Get App Conversation Start Tasks |
| GET | `/api/v1/app-conversations/start-tasks/count` | Count App Conversation Start Tasks |
| GET | `/api/v1/app-conversations/start-tasks/search` | Search App Conversation Start Tasks |
| POST | `/api/v1/app-conversations/stream-start` | Stream App Conversation Start |
| DELETE | `/api/v1/app-conversations/{conversation_id}` | Delete App Conversation |
| PATCH | `/api/v1/app-conversations/{conversation_id}` | Update App Conversation |
| GET | `/api/v1/app-conversations/{conversation_id}/download` | Export Conversation |
| GET | `/api/v1/app-conversations/{conversation_id}/file` | Read Conversation File |
| GET | `/api/v1/app-conversations/{conversation_id}/files` | List Conversation Files |
| GET | `/api/v1/app-conversations/{conversation_id}/git/changes` | Get Conversation Git Changes |
| GET | `/api/v1/app-conversations/{conversation_id}/git/diff` | Get Conversation Git Diff |
| GET | `/api/v1/app-conversations/{conversation_id}/hooks` | Get Conversation Hooks |
| POST | `/api/v1/app-conversations/{conversation_id}/mcp` | Add Conversation Mcp Servers |
| GET | `/api/v1/app-conversations/{conversation_id}/plan` | Get Conversation Plan |
| POST | `/api/v1/app-conversations/{conversation_id}/secrets` | Add Conversation Secrets |
| POST | `/api/v1/app-conversations/{conversation_id}/send-message` | Send Message To Conversation |
| GET | `/api/v1/app-conversations/{conversation_id}/skills` | Get Conversation Skills |
| POST | `/api/v1/app-conversations/{conversation_id}/switch_acp_effort` | Switch Conversation Acp Effort |
| POST | `/api/v1/app-conversations/{conversation_id}/switch_acp_model` | Switch Conversation Acp Model |
| POST | `/api/v1/app-conversations/{conversation_id}/switch_profile` | Switch Conversation Profile |

### Events (3)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/v1/conversation/{conversation_id}/events` | Batch Get Events |
| GET | `/api/v1/conversation/{conversation_id}/events/count` | Count Events |
| GET | `/api/v1/conversation/{conversation_id}/events/search` | Search Events |

### Git (6)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/v1/git/branches/search` | Search Branches |
| GET | `/api/v1/git/installations/search` | Search User Installations |
| GET | `/api/v1/git/repositories/details` | Get Repository Details |
| GET | `/api/v1/git/repositories/search` | Search Repositories |
| GET | `/api/v1/git/suggested-tasks/search` | Search Suggested Tasks |
| GET | `/api/v1/gitlab-relay/availability` | Get Gitlab Relay Availability |

### IDP (11)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/idp/password` | Idp Has Password |
| POST | `/api/idp/password` | Idp Set Password |
| POST | `/api/idp/password-users` | Create Password User |
| POST | `/api/idp/signup-links` | Create Signup Link |
| GET | `/api/idp/status` | Idp Status |
| GET | `/oauth/idp/invite` | Idp Invite Form |
| POST | `/oauth/idp/invite` | Idp Invite Accept |
| GET | `/oauth/idp/login` | Idp Login Form |
| POST | `/oauth/idp/login` | Idp Login |
| GET | `/oauth/idp/signup` | Idp Signup Form |
| POST | `/oauth/idp/signup` | Idp Signup |

### Keys (8)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/keys` | List Api Keys |
| POST | `/api/keys` | Create Api Key |
| GET | `/api/keys/current` | Get Current Api Key |
| GET | `/api/keys/llm/byor` | Get Llm Api Key For Byor |
| GET | `/api/keys/llm/byor/permitted` | Check Byor Permitted |
| POST | `/api/keys/llm/byor/refresh` | Refresh Llm Api Key For Byor |
| POST | `/api/keys/llm/managed/refresh` | Refresh Managed Llm Api Key |
| DELETE | `/api/keys/{key_id}` | Delete Api Key |

### License (5)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/license` | Get License |
| PUT | `/api/license` | Save License |
| POST | `/api/license/refresh` | Refresh License |
| GET | `/api/license/status` | Get License Status |
| GET | `/api/license/usage` | Get License Usage |

### MCP (4)

| Method | Path | Ringkasan |
| --- | --- | --- |
| POST | `/api/v1/mcp/oauth/start` | Start an MCP OAuth install probe |
| GET | `/api/v1/mcp/oauth/status/{job_id}` | Get an MCP OAuth install probe status |
| POST | `/api/v1/mcp/servers/{server_name}/call-tool` | Call a tool on a connected MCP server |
| POST | `/api/v1/mcp/test` | Test an MCP server configuration |

### Model Catalog (4)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/admin/models` | Search Verified Models |
| POST | `/api/admin/models` | Create Verified Model |
| DELETE | `/api/admin/models/{provider}/{model_name}` | Delete Verified Model |
| PUT | `/api/admin/models/{provider}/{model_name}` | Update Verified Model |

### Model Catalog (deprecated) (4)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/admin/verified-models` | Search Verified Models |
| POST | `/api/admin/verified-models` | Create Verified Model |
| DELETE | `/api/admin/verified-models/{provider}/{model_name}` | Delete Verified Model |
| PUT | `/api/admin/verified-models/{provider}/{model_name}` | Update Verified Model |

### OAuth v2 (9)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/oauth/git-providers` | Oauth V2 List Git Providers |
| POST | `/oauth/git-providers/{provider_id}/check` | Oauth V2 Check Git Provider |
| GET | `/oauth/idp-login` | Oauth V2 Idp Login |
| GET | `/oauth/idp-providers` | Oauth V2 List Idp Providers |
| GET | `/oauth/providers` | Oauth V2 List Providers |
| DELETE | `/oauth/{provider_id}` | Oauth V2 Unlink |
| GET | `/oauth/{provider_id}/callback` | Oauth V2 Callback |
| POST | `/oauth/{provider_id}/link` | Oauth V2 Link |
| GET | `/oauth/{provider_id}/login` | Oauth V2 Login |

### Org Canvas Apps (9)

| Method | Path | Ringkasan |
| --- | --- | --- |
| POST | `/api/organizations/{org_id}/canvas-extensions/install` | Install Org Canvas App |
| GET | `/api/organizations/{org_id}/canvas-extensions/installed` | List Org Canvas Apps |
| DELETE | `/api/organizations/{org_id}/canvas-extensions/installed/{name}` | Uninstall Org Canvas App |
| PATCH | `/api/organizations/{org_id}/canvas-extensions/installed/{name}` | Set Org Canvas App Enabled |
| GET | `/api/organizations/{org_id}/canvas-extensions/installed/{name}/bundle` | Get Org Canvas App Bundle |
| GET | `/api/organizations/{org_id}/canvas-extensions/installed/{name}/storage` | List Org Canvas App Storage |
| DELETE | `/api/organizations/{org_id}/canvas-extensions/installed/{name}/storage/{key}` | Delete Org Canvas App Storage Value |
| GET | `/api/organizations/{org_id}/canvas-extensions/installed/{name}/storage/{key}` | Get Org Canvas App Storage Value |
| PUT | `/api/organizations/{org_id}/canvas-extensions/installed/{name}/storage/{key}` | Put Org Canvas App Storage Value |

### Org MCP Servers (6)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/organizations/{org_id}/mcp-servers` | List Org Mcp Servers |
| POST | `/api/organizations/{org_id}/mcp-servers` | Create Org Mcp Server |
| DELETE | `/api/organizations/{org_id}/mcp-servers/{name}` | Delete Org Mcp Server |
| PUT | `/api/organizations/{org_id}/mcp-servers/{name}` | Update Org Mcp Server |
| DELETE | `/api/organizations/{org_id}/mcp-servers/{name}/connection` | Disconnect Org Mcp Server |
| PUT | `/api/organizations/{org_id}/mcp-servers/{name}/connection` | Connect Org Mcp Server |

### Org Sandbox Access (2)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/organizations/{org_id}/sandbox-access` | Get Org Sandbox Access |
| PUT | `/api/organizations/{org_id}/sandbox-access` | Update Org Sandbox Access |

### Org Secrets (7)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/organizations/{org_id}/secrets` | List Org Secrets |
| POST | `/api/organizations/{org_id}/secrets` | Create Org Secret |
| DELETE | `/api/organizations/{org_id}/secrets/{secret_name}` | Delete Org Secret |
| PUT | `/api/organizations/{org_id}/secrets/{secret_name}` | Update Org Secret |
| PUT | `/api/organizations/{org_id}/secrets/{secret_name}/delivery` | Update Org Secret Delivery |
| PUT | `/api/organizations/{org_id}/secrets/{secret_name}/value` | Replace Org Secret Value |
| GET | `/api/organizations/{org_id}/secrets/{secret_name}/version` | Get Org Secret Value Version |

### Organization Model Routers (7)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/organizations/{org_id}/meta-profiles` | List Meta Profiles |
| PATCH | `/api/organizations/{org_id}/meta-profiles` | Update Meta Profile Settings |
| DELETE | `/api/organizations/{org_id}/meta-profiles/{name}` | Delete Meta Profile |
| GET | `/api/organizations/{org_id}/meta-profiles/{name}` | Get Meta Profile |
| POST | `/api/organizations/{org_id}/meta-profiles/{name}` | Save Meta Profile |
| POST | `/api/organizations/{org_id}/meta-profiles/{name}/activate` | Activate Meta Profile |
| POST | `/api/organizations/{org_id}/meta-profiles/{name}/deactivate` | Deactivate Meta Profile |

### Organization Profiles (6)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/organizations/{org_id}/profiles` | List Profiles |
| DELETE | `/api/organizations/{org_id}/profiles/{name}` | Delete Profile |
| GET | `/api/organizations/{org_id}/profiles/{name}` | Get Profile |
| POST | `/api/organizations/{org_id}/profiles/{name}` | Save Profile |
| POST | `/api/organizations/{org_id}/profiles/{name}/activate` | Activate Profile |
| POST | `/api/organizations/{org_id}/profiles/{name}/rename` | Rename Profile |

### Organization Provider Connections (4)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/organizations/{org_id}/provider-connections` | List Provider Connections |
| POST | `/api/organizations/{org_id}/provider-connections` | Create Provider Connection |
| DELETE | `/api/organizations/{org_id}/provider-connections/{connection_id}` | Delete Provider Connection |
| PATCH | `/api/organizations/{org_id}/provider-connections/{connection_id}` | Update Provider Connection |

### Orgs (36)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/organizations` | List User Orgs |
| POST | `/api/organizations` | Create Org |
| GET | `/api/organizations/app` | Get Org App Settings |
| POST | `/api/organizations/app` | Update Org App Settings |
| GET | `/api/organizations/llm` | Get Legacy Org Defaults Settings |
| POST | `/api/organizations/llm` | Update Legacy Org Defaults Settings |
| DELETE | `/api/organizations/{org_id}` | Delete Org |
| GET | `/api/organizations/{org_id}` | Get Org |
| PATCH | `/api/organizations/{org_id}` | Update Org |
| GET | `/api/organizations/{org_id}/budgets` | Get Org Budget Settings |
| PATCH | `/api/organizations/{org_id}/budgets` | Update Org Budget Settings |
| GET | `/api/organizations/{org_id}/budgets/me` | Get My Org Budget |
| DELETE | `/api/organizations/{org_id}/budgets/overrides/{user_id}` | Delete Org Budget Override |
| PUT | `/api/organizations/{org_id}/budgets/overrides/{user_id}` | Upsert Org Budget Override |
| GET | `/api/organizations/{org_id}/conversations` | List Org Conversations |
| GET | `/api/organizations/{org_id}/conversations/export` | Export Org Conversations Csv |
| GET | `/api/organizations/{org_id}/conversations/my-usage` | Get My Org Conversation Usage Stats |
| GET | `/api/organizations/{org_id}/conversations/stats` | Get Org Conversation Stats |
| GET | `/api/organizations/{org_id}/conversations/usage-stats` | Get Org Conversation Usage Stats |
| GET | `/api/organizations/{org_id}/conversations/user-usage` | Get Org Conversation User Usage Stats |
| GET | `/api/organizations/{org_id}/conversations/{conversation_id}` | Get Org Conversation |
| POST | `/api/organizations/{org_id}/conversations/{conversation_id}/stop` | Stop Org Conversation |
| GET | `/api/organizations/{org_id}/conversations/{conversation_id}/usage` | Get Org Conversation Usage |
| GET | `/api/organizations/{org_id}/git-claims` | Get Git Claims |
| POST | `/api/organizations/{org_id}/git-claims` | Claim Git Organization |
| DELETE | `/api/organizations/{org_id}/git-claims/{claim_id}` | Disconnect Git Organization |
| GET | `/api/organizations/{org_id}/me` | Get Me |
| GET | `/api/organizations/{org_id}/members` | Get Org Members |
| GET | `/api/organizations/{org_id}/members/count` | Get Org Members Count |
| GET | `/api/organizations/{org_id}/members/financial` | Get Org Members Financial |
| DELETE | `/api/organizations/{org_id}/members/{user_id}` | Remove Org Member |
| GET | `/api/organizations/{org_id}/members/{user_id}` | Get Org Member |
| PATCH | `/api/organizations/{org_id}/members/{user_id}` | Update Org Member |
| GET | `/api/organizations/{org_id}/settings` | Get Org Defaults Settings |
| PATCH | `/api/organizations/{org_id}/settings` | Update Org Defaults Settings |
| POST | `/api/organizations/{org_id}/switch` | Switch Org |

### Pending Messages (1)

| Method | Path | Ringkasan |
| --- | --- | --- |
| POST | `/api/v1/conversations/{conversation_id}/pending-messages` | Queue Pending Message |

### Quota (3)

| Method | Path | Ringkasan |
| --- | --- | --- |
| POST | `/api/quota/increase-request` | Create Quota Increase Request |
| GET | `/api/quota/status` | Get Quota Status |
| GET | `/api/quota/verify` | Verify Quota Increase |

### Release (1)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/v1/release` | Get Release Info |

### SAML (3)

| Method | Path | Ringkasan |
| --- | --- | --- |
| POST | `/saml/{provider_id}/acs` | Saml Acs |
| GET | `/saml/{provider_id}/login` | Saml Login |
| GET | `/saml/{provider_id}/metadata` | Saml Metadata |

### Sandbox (11)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/v1/sandbox-specs` | Batch Get Sandbox Specs |
| GET | `/api/v1/sandbox-specs/search` | Search Sandbox Specs |
| GET | `/api/v1/sandboxes` | Batch Get Sandboxes |
| POST | `/api/v1/sandboxes` | Start Sandbox |
| GET | `/api/v1/sandboxes/search` | Search Sandboxes |
| POST | `/api/v1/sandboxes/start-with-agent-profile` | Start Sandbox With Agent Profile |
| DELETE | `/api/v1/sandboxes/{sandbox_id}` | Delete Sandbox |
| POST | `/api/v1/sandboxes/{sandbox_id}/pause` | Pause Sandbox |
| POST | `/api/v1/sandboxes/{sandbox_id}/resume` | Resume Sandbox |
| GET | `/api/v1/sandboxes/{sandbox_id}/settings/secrets` | List Secret Names |
| GET | `/api/v1/sandboxes/{sandbox_id}/settings/secrets/{secret_name}` | Get Secret Value |

### Secrets (8)

| Method | Path | Ringkasan |
| --- | --- | --- |
| POST | `/api/v1/secrets` | Create Custom Secret |
| DELETE | `/api/v1/secrets/git-providers` | Unset Provider Tokens |
| POST | `/api/v1/secrets/git-providers` | Store Provider Tokens |
| GET | `/api/v1/secrets/oauth-tokens` | List Oauth Token Secrets |
| GET | `/api/v1/secrets/proxy-delivery` | Get Secret Proxy Availability |
| GET | `/api/v1/secrets/search` | Search Custom Secrets |
| DELETE | `/api/v1/secrets/{secret_id}` | Delete Custom Secret |
| PUT | `/api/v1/secrets/{secret_id}` | Update Custom Secret |

### Service (8)

| Method | Path | Ringkasan |
| --- | --- | --- |
| POST | `/api/service/audit-events` | Record Audit Event For Service |
| GET | `/api/service/automation/runtime-policy` | Get Automation Runtime Policy |
| GET | `/api/service/health` | Service Health |
| POST | `/api/service/orgs/{org_id}/factories/{factory_id}/deleted` | Factory Deleted |
| POST | `/api/service/users/{user_id}/orgs/{org_id}/api-keys` | Get Or Create Api Key For User |
| DELETE | `/api/service/users/{user_id}/orgs/{org_id}/api-keys/{key_name}` | Delete User Api Key |
| GET | `/api/service/users/{user_id}/orgs/{org_id}/membership` | Get Org Member Info |
| POST | `/api/service/users/{user_id}/orgs/{org_id}/secret-lookups` | Create Secret Lookups |

### Service Accounts (13)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/organizations/{org_id}/service-accounts` | List Service Accounts |
| POST | `/api/organizations/{org_id}/service-accounts` | Create Service Account |
| DELETE | `/api/organizations/{org_id}/service-accounts/{sa_id}` | Delete Service Account |
| GET | `/api/organizations/{org_id}/service-accounts/{sa_id}` | Get Service Account |
| PATCH | `/api/organizations/{org_id}/service-accounts/{sa_id}` | Update Service Account |
| POST | `/api/organizations/{org_id}/service-accounts/{sa_id}/disable` | Disable Service Account |
| POST | `/api/organizations/{org_id}/service-accounts/{sa_id}/enable` | Enable Service Account |
| DELETE | `/api/organizations/{org_id}/service-accounts/{sa_id}/git-connection` | Delete Service Account Git Connection |
| GET | `/api/organizations/{org_id}/service-accounts/{sa_id}/git-connection` | Get Service Account Git Connection |
| PUT | `/api/organizations/{org_id}/service-accounts/{sa_id}/git-connection` | Put Service Account Git Connection |
| GET | `/api/organizations/{org_id}/service-accounts/{sa_id}/secrets` | List Service Account Secrets |
| DELETE | `/api/organizations/{org_id}/service-accounts/{sa_id}/secrets/{secret_name}` | Delete Service Account Secret |
| PUT | `/api/organizations/{org_id}/service-accounts/{sa_id}/secrets/{secret_name}` | Put Service Account Secret |

### Settings (10)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/v1/settings` | Load Settings |
| POST | `/api/v1/settings` | Store Settings |
| GET | `/api/v1/settings/agent-schema` | Load Settings Schema |
| GET | `/api/v1/settings/conversation-schema` | Load Conversation Settings Schema |
| GET | `/api/v1/settings/profiles` | List Profiles |
| DELETE | `/api/v1/settings/profiles/{name}` | Delete Profile |
| GET | `/api/v1/settings/profiles/{name}` | Get Profile |
| POST | `/api/v1/settings/profiles/{name}` | Save Profile |
| POST | `/api/v1/settings/profiles/{name}/activate` | Activate Profile |
| POST | `/api/v1/settings/profiles/{name}/rename` | Rename Profile |

### Sharing (6)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/shared-conversations` | Batch Get Shared Conversations |
| GET | `/api/shared-conversations/search` | Search Shared Conversations |
| GET | `/api/shared-events` | Batch Get Shared Events |
| GET | `/api/shared-events/count` | Count Shared Events |
| GET | `/api/shared-events/search` | Search Shared Events |
| GET | `/api/shared-events/{conversation_id}/{event_id}` | Get Shared Event |

### Skills (3)

| Method | Path | Ringkasan |
| --- | --- | --- |
| POST | `/api/v1/skills/marketplace-check` | Check Marketplace |
| POST | `/api/v1/skills/marketplace-skills` | Get Marketplace Skills |
| GET | `/api/v1/skills/search` | Search Skills |

### Status (3)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/alive` | Alive |
| GET | `/health` | Health |
| GET | `/server_info` | Get Server Info |

### Tools (1)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/tools/catalog` | Get Tool Catalog |

### User (4)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/v1/users/git-info` | Get Current User Git Info |
| GET | `/api/v1/users/git-organizations` | Get Current User Git Organizations |
| DELETE | `/api/v1/users/git-providers/{provider}` | Disconnect Git Provider |
| GET | `/api/v1/users/me` | Get Current User Saas |

### Webhooks (5)

| Method | Path | Ringkasan |
| --- | --- | --- |
| POST | `/api/v1/webhooks/conversations` | On Conversation Update |
| POST | `/api/v1/webhooks/conversations/{conversation_id}/children` | Start Child Conversation |
| POST | `/api/v1/webhooks/events/{conversation_id}` | On Event |
| POST | `/api/v1/webhooks/mcp-oauth-state` | On Mcp Oauth State Update |
| GET | `/api/v1/webhooks/secrets` | Get Secret |

### Worklogs (14)

| Method | Path | Ringkasan |
| --- | --- | --- |
| GET | `/api/organizations/{org_id}/factories/{factory_id}/entries` | List Default Entries |
| POST | `/api/organizations/{org_id}/factories/{factory_id}/entries` | Create Default Entry |
| GET | `/api/organizations/{org_id}/factories/{factory_id}/worklogs` | List Worklogs |
| POST | `/api/organizations/{org_id}/factories/{factory_id}/worklogs` | Create Worklog |
| DELETE | `/api/organizations/{org_id}/factories/{factory_id}/worklogs/{worklog}` | Delete Worklog |
| PATCH | `/api/organizations/{org_id}/factories/{factory_id}/worklogs/{worklog}` | Update Worklog |
| GET | `/api/organizations/{org_id}/factories/{factory_id}/worklogs/{worklog}/entries` | List Entries |
| POST | `/api/organizations/{org_id}/factories/{factory_id}/worklogs/{worklog}/entries` | Create Entry |
| GET | `/api/organizations/{org_id}/worklog-summaries` | Worklog Summaries |
| GET | `/api/service/worklog` | Run List Worklogs |
| GET | `/api/service/worklog/entries` | Run List Default Entries |
| POST | `/api/service/worklog/entries` | Run Create Default Entry |
| GET | `/api/service/worklog/{worklog}/entries` | Run List Entries |
| POST | `/api/service/worklog/{worklog}/entries` | Run Create Entry |
---

## Perbandingan dengan aplikasi Android

`app/src/main/java/dev/rollinkxx/openhands/data/OpenHandsApi.kt` memakai 56 endpoint (55 di antaranya cocok persis dengan spesifikasi; `/api/v1/conversations/{id}/pending-messages` ada di tag *Pending Messages*). Ini berarti masih ada sekitar 85 endpoint non-admin, non-integrasi, non-SSO yang belum dipakai dan relevan untuk aplikasi.

Endpoint yang dipakai aplikasi (sudah tercakup di daftar atas): `users/me`, `users/git-info`, `users/git-organizations`, `app-conversations` (search, count, batch, start, start-tasks, patch, delete, send-message, switch_acp_model/profile/effort, files, file, git/changes, git/diff, plan, download, secrets), `conversation/{id}/events/search`, `conversations/{id}/pending-messages`, `sandboxes` (search, pause, resume, delete), `agent-profiles` (list, launch-options), `settings/profiles` (list, create, delete), `skills/search`, `billing/credits`, `quota/status`, `keys` (list, create, current, delete), `secrets` (search, create, update, delete), `git/repositories/search`, `git/branches/search`, `git/suggested-tasks/search`, `sandbox-specs/search`, `config/models/search`, `release`, `organizations` (list, switch, my-usage, budgets/me, audit-events, export, stop).

---

## Ide lanjutan (prioritas untuk aplikasi Android)

### P1 — cepat, dampak langsung

1. **Mulai percakapan dengan streaming (`POST /api/v1/app-conversations/stream-start`)**. Menggantikan polling `start-tasks` setelah kirim, jadi status "menyiapkan sandbox" bergerak real-time dan tidak perlu beberapa request berurutan. Ide: tampilkan langkah start (sandbox → agent → siap) di layar Percakapan Baru.
2. **Panel "Agen & Skill" di detail percakapan**. `GET /api/v1/app-conversations/{id}/hooks` dan `GET /api/v1/app-conversations/{id}/skills` menunjukkan hook dan skill yang aktif di percakapan itu. Tap untuk lihat detail, cocok masuk panel kerja (tab baru atau seksi di tab Plan).
3. **Ambil event per id (`GET /api/v1/conversation/{id}/events` dan `/events/count`)**. Bisa dipakai untuk sinkronisasi delta setelah koneksi putus: hitung jumlah event lalu ambil hanya id yang belum ada, jadi lebih hemat dari `mergeEvents` + halaman 30. Bagus untuk mode offline: antrean Room bisa disusulkan cepat saat kembali online.
4. **Kelola profil lebih lengkap**: `GET /api/v1/settings/profiles/{name}`, `POST .../activate`, `POST .../rename`; juga `GET /api/agent-profiles/{name}`, `POST /api/agent-profiles/{name}`, `DELETE`, `POST .../activate`, `POST .../deactivate`. Layar Pengaturan bisa menambah aksi "Jadikan aktif" dan "Ganti nama", bukan hanya tambah/hapus.
5. **Katalog tool (`GET /api/tools/catalog`)**. Layar info statis berisi daftar tool yang tersedia untuk agen (bash, editor, browser, dll.) di Pengaturan → Server. Murah, tanpa state rumit.
6. **Detail repo dan instalasi Git**: `GET /api/v1/git/repositories/details` dan `GET /api/v1/git/installations/search` di layar Percakapan Baru untuk menampilkan deskripsi repo dan akun GitHub terhubung; `DELETE /api/v1/users/git-providers/{provider}` untuk tombol "Putuskan GitHub" di Pengaturan → Akun GitHub.
7. **Request tambah kuota (`POST /api/quota/increase-request`, `GET /api/quota/verify`)**. Tombol "Minta kuota tambahan" di kartu kredit saat saldo menipis.

### P2 — fitur menengah

8. **MCP server**: `GET/POST/PUT/DELETE /api/organizations/{org_id}/mcp-servers`, `PUT/DELETE .../connection`, `POST /api/v1/app-conversations/{id}/mcp`, `POST /api/v1/mcp/test`. Layar baru "MCP" di Pengaturan untuk menambah server MCP ke percakapan; `mcp/test` berguna sebagai tombol "Uji koneksi".
9. **Berbagi percakapan**: `GET /api/shared-conversations/search`, `GET /api/shared-conversations?ids=`, `GET /api/shared-events/search`, `/events/count`, `GET /api/shared-events/{conversation_id}/{event_id}`. Layar "Dibagikan dengan saya" atau buka tautan share di aplikasi tanpa ke browser.
10. **Kelola organisasi di Pengaturan**: `GET /api/organizations/{org_id}`, `GET/PATCH /api/organizations/{org_id}/settings`, `GET/PATCH .../budgets`, `GET .../members`, `/members/count`, `/members/financial`, `PATCH/DELETE .../members/{user_id}`, `POST/DELETE .../members/invite`. Menampilkan anggota, sisa anggaran per anggota, dan undangan; semua sudah punya padanan di web.
11. **Statistik & pemakaian organisasi**: `GET /api/organizations/{org_id}/conversations/stats`, `/usage-stats`, `/user-usage`, `GET .../conversations/{id}`, `GET .../conversations/{id}/usage`. Kartu grafik kecil di Pengaturan → Pemakaian (biaya per percakapan, per anggota).
12. **Secret tingkat organisasi dan bukti auditnya**: `GET/POST/PUT/DELETE /api/organizations/{org_id}/secrets`, `PUT .../secrets/{name}/delivery`, `PUT .../secrets/{name}/value`, `GET .../version`, `GET .../audit-events/secrets`. Melengkapi kelola secret personal yang sudah ada.
13. **Secret Git dan OAuth**: `POST /api/v1/secrets/git-providers`, `DELETE /api/v1/secrets/git-providers`, `GET /api/v1/secrets/oauth-tokens`, `GET /api/v1/secrets/proxy-delivery`. Status token Git dan ketersediaan proxy secret di Pengaturan.
14. **Sumber daya sandbox**: `GET /api/v1/sandboxes/{id}/settings/secrets` (nama secret yang masuk ke sandbox), `GET /api/v1/sandbox-specs` (batch id), `POST /api/v1/sandboxes/start-with-agent-profile` untuk mulai sandbox dengan profil agen tertentu.
15. **Marketplace skill**: `POST /api/v1/skills/marketplace-check` dan `POST /api/v1/skills/marketplace-skills`. Layar pilih skill di Percakapan Baru bisa menampilkan skill dari marketplace, bukan hanya `skills/search`.
16. **Daftar percakapan organisasi**: `GET /api/organizations/{org_id}/conversations`, `PATCH/DELETE /api/organizations/{org_id}` (kelola org), `POST /api/organizations` (buat org). Filter "Semua percakapan organisasi" untuk admin.

### P3 — opsional atau untuk nanti

17. **Billing**: `GET /api/billing/subscription-access`, `POST /api/billing/has-payment-method`, `POST /api/billing/create-checkout-session`. Hanya berguna jika suatu saat aplikasi membuka halaman langganan lewat Custom Tab browser.
18. **Service account, provider connection, git-claims, sandbox-access, meta-profile, profile org**: `.../service-accounts`, `.../provider-connections`, `.../git-claims`, `.../sandbox-access`, `.../meta-profiles`, `.../profiles`. Untuk aplikasi admin organisasi; sebaiknya tidak dibangun dulu.
19. **Fitur desktop/web yang tidak cocok untuk HP**: canvas extensions (`/api/organizations/{org_id}/canvas-extensions`), factories & worklogs (`/api/organizations/{org_id}/factories/...`, `GET /api/service/worklog...`), license (`/api/license*`), admin instance (`/api/admin/*`), webhook/event integrasi (`/integration/*`, `/api/v1/webhooks/*`), OAuth/SAML/IDP/Slack, analytics. Lewati semua ini.
20. **Kunci API dan email/logout akun web**: `POST /api/authenticate`, `/api/logout`, `/api/email`, `PUT /api/email/resend`, `GET /api/email/verified`. Itu sesi web (cookie), bukan API key; aplikasi mobile sebaiknya tetap memakai `/api/keys` yang sudah dipakai.

### Catatan teknis

- Semua endpoint yang dipakai aplikasi tidak ada yang dihapus di versi server `1.116.2`; API V0 (`/api/conversations`) sudah tidak muncul di spesifikasi ini, jadi tidak ada yang perlu dimigrasi dari sisi aplikasi.
- Beberapa endpoint memerlukan peran admin/organisasi; `POST /api/v1/sandboxes/{id}/pause|resume` dan `.../stop` memang bergantung pada keanggotaan organisasi. Sebelum membuat fitur baru, cek beberapa endpoint kandidat dengan kunci yang ada lewat `curl` kecil.
