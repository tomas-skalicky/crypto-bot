# crypto-bot

[![Build](https://github.com/tomas-skalicky/crypto-bot/actions/workflows/build.yml/badge.svg)](https://github.com/tomas-skalicky/crypto-bot/actions/workflows/build.yml)

A command-line program which regularly buys Bitcoin for a fixed amount of euros
on [Kraken](https://www.kraken.com/) and reports to Slack. Written in Java, built
with Gradle.

Build it with JDK 27:

```shell script
./gradlew build
```

Check that all used dependencies are declared and all declared ones are used:

```shell script
./gradlew analyzeDependencies --no-configuration-cache
```

# When to use this bot

You want to invest in cryptocurrencies long term. You want to buy them and hold
them for a long time because you believe their price will grow in time. You
still want to **mitigate effects of bad market timing**, hence you want to **buy
periodically** a smaller amount of cryptocurrency for the current price over a
longer period. For this purpose you can use this bot.

# How is the bot triggered

The bot is periodically executed, e.g. by crontab or anacron(tab). Each execution
places at most one order. How often the bot really buys is determined by the
input parameter `minOffsetFromOpenDateTimeOfLastBuyOrderInHours`, not by the
schedule.

## Installation

```shell script
./gradlew :application:installDist
```

creates the start script `application/build/install/crypto-bot/bin/crypto-bot`.
`./gradlew clean` removes it. The bot needs JDK 27 or later as well.

Save the input parameters to a file, one name or value per line:

```
--baseCurrency
EUR
--quoteCurrency
BTC
--volumeInBaseCurrencyToInvestPerRun
50
--tradingPlatformName
kraken
--tradingPlatformApiKey
<your_trading_platform_api_key>
--tradingPlatformApiSecret
<your_trading_platform_api_secret>
--offsetRatioOfLimitPriceToBidPriceInDecimal
0.01
--minOffsetFromOpenDateTimeOfLastBuyOrderInHours
48
--slackWebhookUrl
<your_slack_webhook_url_to_be_notified>
```

The file contains the API secret, so make it readable only by you
(`chmod 600 <arguments_file>`) and keep it out of git. Use an API key which is not
allowed to withdraw funds.

Never publish a Build Scan of a build which gets the API key and secret as
arguments: the scan would very likely contain them.

## Crontab

Use `crontab -e` to configure an execution of the bot in your user specific
crontab.

```shell script
# minute hour day-of-month month day-of-week command
0 * * * * cd <project_home> && JAVA_HOME=<java_home> flock -n /tmp/crypto-bot.lock application/build/install/crypto-bot/bin/crypto-bot @<arguments_file>
```

The configuration above executes the bot every hour if the machine is running.
`flock` prevents two executions at the same time, which could both place an order.

## Anacron(tab)

Anacron is suitable for machines which are not running all the time. It executes
the bot at most once a day. Modify /etc/anacrontab to configure Anacron for the
bot.

```shell script
# period-in-days delay-in-minutes job-identifier command
@daily 5 crypto-bot cd <project_home> && JAVA_HOME=<java_home> flock -n /tmp/crypto-bot.lock application/build/install/crypto-bot/bin/crypto-bot @<arguments_file> 2>&1 | /usr/bin/logger -i
```

The delay of 5 minutes is configured to prevent Anacron from executing the bot
immediately at boot time. The redirect of the stdout and stderr to
/usr/bin/logger makes sure the application logs land in the syslog. For more
details how I configured user specific Anacron,
see https://github.com/tomas-skalicky/scripts/commit/d09997dae44c0dc776d32e69db511e47a4f3deb2

## Input parameters

* `baseCurrency` ... Currency to sell, to buy quoted currency. Currently supported:
  EUR
* `quoteCurrency` ... Currency to buy. Currently supported: BTC
* `volumeInBaseCurrencyToInvestPerRun` ... How much of the base currency will be
  intended to be invested into the market currency per run of this bot
* `volumeMultipliers` ... Volume multipliers based on purchase price. Simple way
  how to buy more when price is lower and vice versa. String containing
  semicolon (;) separated pairs. Each pair is in a format
  `<upper_bound_price>:<multiplier_of_volume>` and pairs are sorted in ascending order by the upper
  bound price. The multiplier of volume is always mandatory. The upper bound 
  price is mandatory for all pairs except the last one. The last upper bound 
  price must not be provided. It means that the last multiplier is for all 
  purchase prices greater than the upper bound price of the pair before the 
  last pair. Usage: the value of input parameter 
  'volumeInBaseCurrencyToInvestPerRun' is multiplied by a multiplier 
  associated with least upper bound price being greater the purchase price. 
  There must be always a multiplier for each purchase price. Example: 
  '18000:1.4;20000:1.1;100000:1;:0.7'. If purchase price < 18000, the volume 
  is multiplied by 1.4. We want to buy 40% more than by default. If 18000 <= 
  purchase price < 20000, the volume is multiplied by 1.1. We want to buy 10% 
  more than by default. If 20000 <= purchase price < 100000, the volume 
  stays unchanged. If 100000 <= purchase price, the volume is reduced by 30%.
  Default value is ':1'.
* `tradingPlatformName` ... Name of trading platform. Currently supported
  platforms: kraken
* `tradingPlatformApiKey` ... Key for private part of trading platform API
* `tradingPlatformApiSecret` ... Secret for private part of trading platform API
* `offsetRatioOfLimitPriceToBidPriceInDecimal` ... Offset ratio of limit price
  to the bid price. In Decimal. Sample value: 0.01 (= limit price 1% below the
  bid price)
* `minOffsetFromOpenDateTimeOfLastBuyOrderInHours` ... Minimal offset from the
  open date-time of last BUY order. The offset is an integer number of hours.
  Default value is 24. It means the bot can be executed often and the offset
  parameter enforces the frequency of order placing.
* `slackWebhookUrl` ... Slack Webhook to notify the user about placing of
  orders, open and closed orders, etc. Optional. Without it, the bot only logs.

# How the bot works

During each execution the bot performs the following steps in the given order:

1. Retrieves **closed and open orders** of the Bitcoin-Euro market. If the last
   BUY order is younger than the required offset (see input parameters), the
   execution ends. Closed orders without any trade, e.g. expired ones, are
   ignored.

1. Reports the **closed orders** to the user so that the user has an overview how
   the last placed orders were executed. The report covers at least the last 72
   hours. If the required offset is longer than 48 hours, it covers the offset
   and one more day.

1. Reports the **open orders** to the user.

1. Retrieves the current bid price of the configured cryptocurrency pair and
   checks if there is **enough currency available** which should be sold. If there
   is less currency than required, reports the situation to the user and the
   execution ends.

1. Places a **limit buy order** with a slightly lower price than the bid price to
   pay market maker fees. If the bot bought for the current ask price, the user
   would need to pay market taker fees which are typically higher than market
   maker fees. The order expires in 36 hours.

All dates and times in the reports are in the time zone Europe/Berlin.

# Features

## Supported trading platforms

[Kraken](https://www.kraken.com/). ID of the trading platform is passed to the
bot as an argument. See input parameters.

## Supported reporting tools

[Slack](https://slack.com/). Slack Webhook URL is passed to the bot as an
argument. See input parameters.

# Implementation

The program is divided into 4 tiers:

* application ...
    * contains the point where the program starts (the `main` method),
    * parses input arguments,
    * orchestrates the whole program which means all other tiers are
      instantiated and initialized, and
    * delegates the execution to the business logic tier.
* business logic ...
    * contains the rough skeleton of what the bot should do,
    * contains the core of the program, i.e. what the bot should buy, how much
      of it, for which price, under which conditions,
    * places orders on the given trading platform via "connector facades",
    * decides which data needs to be retrieved from the given trading platform
      and asks the "connector facades" for them,
    * decides when the user should be notified via Slack and sends them a
      message via "connector facades" and
    * does not work with domain models specific to trading platforms (classes
      with suffix `Dto`).
* connector facades ...
    * takes requests represented in business logic domain model (classes with
      suffix `Bo`) from "business logic", converts the requests to domain models
      specific to particular trading platforms (classes with suffix `Dto`) and
      passes the converted requests to "connectors". Similarly for responses.
      This helps to decouple the common business logic and trading platform
      specifics.
    * has no low-level knowledge about issuing of requests to (resp. receiving
      of responses from) trading platforms.
* connectors ...
    * knows APIs of trading platforms and uses them,
    * does not work with business logic domain model (classes with suffix `Bo`).

## Technologies

The program is written **without any dependency injection** solution to keep the
source code understandable for the broader audience.

## Coding conventions

### `var` used only when contributing to code readability

The reserved type name `var` is allowed to be used only in situations when its
usage contributes to the code readability, or at least not decrease code
readability. It is unwanted to create a situation that the developer would need
to track down what type a variable is of.

Therefore, use `var` **only**

1. when there is an instance creation on the right side of the expression,
   nothing else (e.g. `var message = "success";`, `var count = 3;`,
   `var user = new User("Tomas", "Skalicky", MaritalStatusEnum.MARRIED);`).
1. when there is a `String` concatenation on the right side of the expression,
   nothing else (e.g.
   `var orderPlacedMessage = priceOrderType.getLabel() + " order to " + orderType.getLabel();`)
   .
1. when there is a factory method invoked, containing no nested factory method
   invocation, followed by no other method invoked on the factory method result,
   on the right side of the expression (
   e.g. `var dateTime = LocalDateTime.of(2020, 4, 26, 11, 30);`,
   `var amount = BigDecimal.valueOf(4988);`,
   `var facade = mock(TradingPlatformPublicApiFacade.class);`,
   `var marketName = Collections.singletonMap("pair", "XBTEUR");`)
1. when there is an enum value on the right side of the expression, nothing
   else (e.g. `var orderType = OrderTypeBoEnum.BUY;`)
1. when there is a `static final` variable (aka constant) on the right side of
   the expression, nothing else (e.g. `var volume = BigDecimal.ZERO;`)
1. when the entire right side of the expression is casted to a certain type (
   e.g.
   `var askArray = (List<String>) inputEntry.getValue().get("a");`)

Do **NOT** use `var` in any other context, like in the following ones:

* `StringBuilder builder = new StringBuilder("user is ").append(user
  );` (violates the rule 3)
* `var orderFlags = ImmutableList.<String>builder().build();` (violates the rule
    3)
* `Collections.unmodifiableMap(Map.of("trades", String.valueOf(trades),
  "start", String.valueOf(from)));` (violates the rule 3)

## Never-ending TODOs:

1. Upgrade to the latest JDK available.
1. Upgrade to the latest Gradle version available.
   See https://gradle.org/releases/
1. Upgrade to the latest versions of used libraries.
   Use `./gradlew dependencyUpdates -Drevision=release` to see potential updates.

## TODOs:

1. Change gradle dependency management. Ignore those dependencies managed by
   BOMs.
1. Add coverage badge on github
