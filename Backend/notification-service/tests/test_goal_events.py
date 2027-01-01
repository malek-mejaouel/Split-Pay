"""Savings goal events -> inbox rows. Run: python -m unittest discover -s tests"""

import json
import unittest

from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker

from app.consumer import ROUTING_KEYS
from app.events import HANDLERS, handle_event
from app.models import Base, Notification
from app.schemas import serialize

USER_ID = "11111111-1111-1111-1111-111111111111"
GOAL_ID = "22222222-2222-2222-2222-222222222222"


class GoalEventsTest(unittest.TestCase):
    def setUp(self):
        engine = create_engine("sqlite://")
        Base.metadata.create_all(engine)
        self.db = sessionmaker(bind=engine)()
        self.addCleanup(engine.dispose)
        self.addCleanup(self.db.close)

    def test_every_handled_event_is_subscribed(self):
        self.assertEqual(set(HANDLERS), set(ROUTING_KEYS))

    def test_goal_reached_notifies_the_goal_owner(self):
        row = handle_event(self.db, "goal.reached", {
            "goalId": GOAL_ID, "userId": USER_ID, "name": "Trip", "targetAmount": 50,
        })

        self.assertEqual(row.user_id, USER_ID)
        self.assertEqual(row.type, "GOAL_REACHED")
        self.assertIn('"Trip" of 50.', row.body)
        self.assertEqual(json.loads(row.extra)["goalId"], GOAL_ID)
        self.assertEqual(serialize(row)["tone"], "green")

    def test_goal_reached_without_a_name_still_notifies(self):
        row = handle_event(self.db, "goal.reached", {"goalId": GOAL_ID, "userId": USER_ID})

        self.assertEqual(row.body, "Congratulations! You reached your savings goal.")

    def test_goal_reached_without_a_user_is_ignored(self):
        self.assertIsNone(handle_event(self.db, "goal.reached", {"goalId": GOAL_ID}))
        self.assertEqual(self.db.query(Notification).count(), 0)


if __name__ == "__main__":
    unittest.main()
