# Example data-pack function, e.g. data/irontalents_rewards/functions/grant_point.mcfunction
# Call it from an advancement reward: { "rewards": { "function": "irontalents_rewards:grant_point" } }
# or from any command source with permission level 2+.
# The function source has command permission and the executing player is @s.
execute as @s run irontalents points add @s 1
