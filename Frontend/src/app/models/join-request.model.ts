/** `GET /api/groups/discover`: a household you are not in. Only its name is public. */
export interface DiscoverableGroup {
  id: string;
  name: string;
  /** `true` while your join request waits for the owner. */
  requested: boolean;
}

/** `GET /api/groups/join-requests`: somebody asking to join a household you own. */
export interface JoinRequest {
  groupId: string;
  groupName: string;
  userId: string;
  firstName: string;
  lastName: string;
  email: string;
  requestedAt: string;
}
